package com.zalmoxis.app

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Shared verified transfer path for WorkManager and the API 34+ user-initiated job adapter. */
object ModelTransferEngine {
    private val transferLocks = ConcurrentHashMap<String, Mutex>()

    data class Progress(val entry: ModelCatalogEntry, val receivedBytes: Long)

    suspend fun download(
        context: Context,
        catalogId: String,
        onProgress: suspend (Progress) -> Unit = {},
    ): File {
        val entry = ModelCatalog.find(catalogId)
            ?: throw InvalidTransferException("This model is not in the approved catalog.")
        requireSafeEntry(entry)
        return transferLocks.computeIfAbsent(entry.id) { Mutex() }.withLock {
            withContext(Dispatchers.IO) { downloadLocked(context, entry, onProgress) }
        }
    }

    private suspend fun downloadLocked(
        context: Context,
        entry: ModelCatalogEntry,
        onProgress: suspend (Progress) -> Unit,
    ): File {
        val installed = File(File(context.filesDir, "models"), entry.fileName)
        val installedIsVerified = installed.isFile &&
            LocalModelCatalog.matchesPinnedDigest(installed, entry.sizeBytes, entry.sha256) &&
            runCatching {
                val actualDigest = LocalModelCatalog.verifyFile(installed)
                LocalModelCatalog.list(context).any {
                    ModelProvisioningManager.isVerifiedInstall(entry, it) &&
                        it.sha256.equals(actualDigest, ignoreCase = true)
                }
            }.getOrDefault(false)
        if (installedIsVerified) {
            onProgress(Progress(entry, entry.sizeBytes))
            return installed
        }
        val staging = File(context.filesDir, "model-downloads").apply { mkdirs() }
        val partial = File(staging, "${entry.id}.part")
        if (partial.exists() && partial.length() >= entry.sizeBytes &&
            !LocalModelCatalog.matchesPinnedDigest(partial, entry.sizeBytes, entry.sha256)) {
            check(partial.delete()) { "Could not remove invalid staged model." }
        }
        checkFreeSpace(context, partial, entry.sizeBytes)
        try {
            if (partial.length() == entry.sizeBytes && LocalModelCatalog.matchesPinnedDigest(partial, entry.sizeBytes, entry.sha256)) {
                onProgress(Progress(entry, entry.sizeBytes))
                return LocalModelCatalog.installDownloaded(context, entry, partial)
            }
            transfer(entry, partial, onProgress)
        } catch (error: InvalidTransferException) {
            // A malformed range or bad digest cannot become valid by appending another retry.
            partial.delete()
            throw error
        }
        return LocalModelCatalog.installDownloaded(context, entry, partial)
    }

    private suspend fun transfer(
        entry: ModelCatalogEntry,
        partial: File,
        onProgress: suspend (Progress) -> Unit,
    ) = withContext(Dispatchers.IO) {
        if (partial.length() > entry.sizeBytes) partial.delete()
        val offset = partial.length()
        val connection = connect(entry.downloadUrl, offset)
        try {
            val status = connection.responseCode
            if (status == 416) {
                if (partial.length() == entry.sizeBytes &&
                    LocalModelCatalog.matchesPinnedDigest(partial, entry.sizeBytes, entry.sha256)
                ) return@withContext
                partial.delete()
                throw IOException("The server rejected the resume range; retrying from byte zero.")
            }
            if (status == 408 || status == 429 || status >= 500) {
                throw IOException("Temporary model server error (HTTP $status).")
            }
            if (status in setOf(400, 401, 403, 404, 410)) {
                throw InvalidTransferException("The model source rejected the download (HTTP $status).")
            }
            val append = when (status) {
                HttpURLConnection.HTTP_PARTIAL -> {
                    val range = parseRange(connection.getHeaderField("Content-Range"))
                    if (!isCompleteResumeRange(range, offset, entry.sizeBytes)) {
                        throw InvalidTransferException("The server returned an invalid resume range.")
                    }
                    true
                }
                HttpURLConnection.HTTP_OK -> {
                    checkFreeSpaceForRestart(partial, entry.sizeBytes)
                    partial.delete()
                    false
                }
                else -> throw InvalidTransferException("Unexpected model server response (HTTP $status).")
            }
            val expectedResponseBytes = entry.sizeBytes - if (append) offset else 0L
            val responseBytes = connection.getHeaderFieldLong("Content-Length", -1L)
            if (responseBytes >= 0 && responseBytes != expectedResponseBytes) {
                throw InvalidTransferException("The server returned an unexpected file length.")
            }

            var received = if (append) offset else 0L
            connection.inputStream.buffered(BUFFER_BYTES).use { input ->
                FileOutputStream(partial, append).buffered(BUFFER_BYTES).use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    var lastUpdate = 0L
                    while (true) {
                        if (!kotlin.coroutines.coroutineContext.isActive) throw CancellationException("Download cancelled")
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        received += count
                        if (received > entry.sizeBytes) {
                            throw InvalidTransferException("The server sent more bytes than expected.")
                        }
                        output.write(buffer, 0, count)
                        val now = System.currentTimeMillis()
                        if (now - lastUpdate >= PROGRESS_INTERVAL_MS) {
                            onProgress(Progress(entry, received))
                            lastUpdate = now
                        }
                    }
                }
            }
            if (partial.length() != entry.sizeBytes) {
                throw IOException("The transfer ended early; its partial file will be resumed.")
            }
            onProgress(Progress(entry, entry.sizeBytes))
        } finally {
            connection.disconnect()
        }
        if (!LocalModelCatalog.matchesPinnedDigest(partial, entry.sizeBytes, entry.sha256)) {
            throw InvalidTransferException("The downloaded model failed its pinned size or SHA-256 check.")
        }
    }

    private fun connect(initial: String, offset: Long): HttpURLConnection {
        var current = URL(initial)
        for (redirect in 0..MAX_REDIRECTS) {
            requireApprovedHost(current)
            val connection = (current.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("User-Agent", "Zalmoxis-Android/1.0")
                if (offset > 0) setRequestProperty("Range", "bytes=$offset-")
            }
            val status = connection.responseCode
            if (status !in REDIRECT_CODES) return connection
            val location = connection.getHeaderField("Location")
            connection.disconnect()
            if (location.isNullOrBlank() || redirect == MAX_REDIRECTS) {
                throw InvalidTransferException("The model source returned an invalid redirect.")
            }
            current = URL(current, location)
        }
        throw InvalidTransferException("Too many redirects from the model source.")
    }

    private fun requireApprovedHost(url: URL) {
        val host = url.host.lowercase()
        val approved = host == "huggingface.co" || host.endsWith(".huggingface.co") ||
            host == "hf.co" || host.endsWith(".hf.co") ||
            host == "storage.googleapis.com" || host == "dl.google.com"
        if (url.protocol != "https" || url.userInfo != null || (url.port != -1 && url.port != 443) || !approved) {
            throw InvalidTransferException("The model source redirected to an unapproved HTTPS host.")
        }
    }

    private fun parseRange(value: String?): Triple<Long, Long, Long> {
        val match = RANGE_PATTERN.matchEntire(value.orEmpty())
            ?: throw InvalidTransferException("The server omitted a valid Content-Range.")
        val values = match.groupValues.drop(1).map { it.toLongOrNull() }
        if (values.any { it == null }) throw InvalidTransferException("Content-Range exceeds supported bounds.")
        return Triple(values[0]!!, values[1]!!, values[2]!!)
    }

    internal fun isCompleteResumeRange(range: Triple<Long, Long, Long>, offset: Long, total: Long): Boolean =
        total > 0L && offset in 0 until total &&
            range.first == offset && range.second == total - 1L && range.third == total

    private fun checkFreeSpaceForRestart(partial: File, total: Long) {
        val available = StatFs(requireNotNull(partial.parentFile).absolutePath).availableBytes
        val reusable = partial.length()
        if (available < (total - reusable).coerceAtLeast(0L) + STORAGE_MARGIN) {
            throw NoSpaceException("Insufficient storage to restart the model transfer.")
        }
    }

    private fun checkFreeSpace(context: Context, partial: File, expected: Long) {
        val remaining = (expected - partial.length()).coerceAtLeast(0L)
        val available = StatFs(context.filesDir.absolutePath).availableBytes
        if (available < remaining + STORAGE_MARGIN) {
            throw NoSpaceException("Free at least ${formatBytes(remaining + STORAGE_MARGIN)} to download this model.")
        }
    }

    private fun requireSafeEntry(entry: ModelCatalogEntry) {
        val expectedHubUrl = "https://huggingface.co/${entry.repoId}/resolve/${entry.revision}/${entry.fileName}?download=true"
        val expectedGalleryUrl = com.zalmoxis.app.gallery.GalleryParityCatalog.find(entry.id)?.downloadUrl
        val validFile = entry.fileName.endsWith(".litertlm", ignoreCase = true) ||
            (entry.purpose == ModelPurpose.IMAGE_SEGMENTATION && entry.fileName.endsWith(".task", ignoreCase = true))
        val validSource = entry.downloadUrl == expectedHubUrl || entry.downloadUrl == expectedGalleryUrl
        val safe = entry.id.matches(Regex("[a-z0-9][a-z0-9.-]{0,79}")) &&
            validFile && '/' !in entry.fileName && '\\' !in entry.fileName &&
            (entry.repoId.matches(Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) ||
                (entry.purpose == ModelPurpose.IMAGE_SEGMENTATION && entry.repoId == "google-storage")) &&
            (entry.revision.matches(Regex("[a-fA-F0-9]{40}")) ||
                (entry.purpose == ModelPurpose.IMAGE_SEGMENTATION && entry.revision.matches(Regex("[0-9]{8}")))) &&
            entry.sizeBytes > 0L &&
            (entry.sha256.isBlank() || entry.sha256.matches(Regex("[a-fA-F0-9]{64}"))) &&
            validSource
        if (!safe) throw InvalidTransferException("Catalog metadata is invalid.")
    }

    private const val MAX_REDIRECTS = 8
    private const val CONNECT_TIMEOUT_MS = 30_000
    private const val READ_TIMEOUT_MS = 60_000
    private const val BUFFER_BYTES = 128 * 1024
    private const val PROGRESS_INTERVAL_MS = 500L
    private const val STORAGE_MARGIN = 128L * 1024 * 1024
    private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    private val RANGE_PATTERN = Regex("bytes ([0-9]+)-([0-9]+)/([0-9]+)")
}

internal class InvalidTransferException(message: String) : Exception(message)
internal class NoSpaceException(message: String) : Exception(message)

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var index = -1
    do {
        value /= 1024.0
        index++
    } while (value >= 1024.0 && index < units.lastIndex)
    return String.format(java.util.Locale.ROOT, "%.1f %s", value, units[index])
}
