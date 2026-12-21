package com.zalmoxis.app.continuity

import java.security.MessageDigest
import java.util.UUID

/** The entry points that may create or continue one task thread. */
enum class TaskInputSource { CHAT, VOICE, SHARE_IN, DOCUMENT, NOTIFICATION }

enum class TaskThreadStatus { ACTIVE, PAUSED, COMPLETED, ARCHIVED }

/** Immutable audit information retained for every input. */
data class TaskProvenance(
    val source: TaskInputSource,
    val sourceId: String? = null,
    val receivedAtEpochMs: Long,
    val origin: String? = null,
    val mimeType: String? = null,
    val uri: String? = null,
    val metadata: Map<String, String> = emptyMap(),
)

/** Raw input before it is normalized into the shared task context. */
data class TaskInput(
    val id: String,
    val text: String? = null,
    val title: String? = null,
    val payloadRef: String? = null,
    val provenance: TaskProvenance,
    val metadata: Map<String, String> = emptyMap(),
)

/** Canonical constructors keep every entry point on the same input contract. */
object TaskInputs {
    fun chat(id: String, text: String, receivedAtEpochMs: Long, conversationId: String? = null, metadata: Map<String, String> = emptyMap()) =
        textInput(id, TaskInputSource.CHAT, text, receivedAtEpochMs, conversationId, "chat", null, null, metadata)

    fun voice(id: String, transcript: String, receivedAtEpochMs: Long, recordingId: String? = null, metadata: Map<String, String> = emptyMap()) =
        textInput(id, TaskInputSource.VOICE, transcript, receivedAtEpochMs, recordingId, "voice", "audio/*", null, metadata)

    fun shareIn(id: String, text: String? = null, title: String? = null, contentUri: String? = null, receivedAtEpochMs: Long, mimeType: String? = null, metadata: Map<String, String> = emptyMap()) =
        TaskInput(id, text, title, contentUri, TaskProvenance(TaskInputSource.SHARE_IN, id, receivedAtEpochMs, "share-in", mimeType, contentUri), metadata)

    fun document(id: String, title: String? = null, documentRef: String, receivedAtEpochMs: Long, mimeType: String? = null, metadata: Map<String, String> = emptyMap()) =
        TaskInput(id, title = title, payloadRef = documentRef, provenance = TaskProvenance(TaskInputSource.DOCUMENT, id, receivedAtEpochMs, "document", mimeType, documentRef), metadata = metadata)

    fun notification(id: String, text: String, receivedAtEpochMs: Long, notificationKey: String? = null, metadata: Map<String, String> = emptyMap()) =
        textInput(id, TaskInputSource.NOTIFICATION, text, receivedAtEpochMs, notificationKey, "notification", null, null, metadata)

    private fun textInput(id: String, source: TaskInputSource, text: String, receivedAtEpochMs: Long, sourceId: String?, origin: String, mimeType: String?, uri: String?, metadata: Map<String, String>) =
        TaskInput(id, text = text, provenance = TaskProvenance(source, sourceId, receivedAtEpochMs, origin, mimeType, uri), metadata = metadata)
}

/** A normalized, source-independent representation used by the task engine. */
data class TaskContext(
    val objective: String,
    val supportingText: List<String> = emptyList(),
    val references: List<String> = emptyList(),
    val sourceInputs: List<String> = emptyList(),
    val sourceKinds: List<TaskInputSource> = emptyList(),
    val metadata: Map<String, String> = emptyMap(),
)

data class TaskThread(
    val id: String,
    val continuityKey: String,
    val title: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val status: TaskThreadStatus = TaskThreadStatus.ACTIVE,
    val inputs: List<TaskInput> = emptyList(),
    val context: TaskContext = TaskContext(objective = ""),
    val version: Long = 1,
)

/**
 * Small, UI-independent backend for preserving a task across chat, voice, share-in,
 * document and notification entry points. Persistence is deliberately left to a
 * caller; [TaskContinuityCodec] provides the portable representation.
 */
class TaskContinuityBackend(
    private val nowEpochMs: () -> Long = { System.currentTimeMillis() },
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
) {
    private val threads = LinkedHashMap<String, TaskThread>()

    @Synchronized
    fun start(input: TaskInput, continuityKey: String = input.provenance.sourceId ?: input.id): TaskThread {
        validateInput(input)
        val timestamp = maxOf(nowEpochMs(), input.provenance.receivedAtEpochMs)
        val thread = TaskThread(
            id = idFactory(), continuityKey = requireKey(continuityKey),
            title = titleFor(input), createdAtEpochMs = timestamp, updatedAtEpochMs = timestamp,
            inputs = listOf(input), context = TaskContextNormalizer.from(listOf(input)),
        )
        threads[thread.id] = thread
        return thread
    }

    @Synchronized
    fun append(threadId: String, input: TaskInput): TaskThread {
        validateInput(input)
        val existing = threads[threadId] ?: error("Unknown task thread: $threadId")
        val merged = TaskThreadMerger.merge(existing, existing.copy(inputs = existing.inputs + input), nowEpochMs())
        threads[threadId] = merged
        return merged
    }

    @Synchronized
    fun merge(threadId: String, incoming: TaskThread): TaskThread {
        val existing = threads[threadId] ?: error("Unknown task thread: $threadId")
        require(incoming.id == threadId) { "Incoming thread id does not match the target thread." }
        return TaskThreadMerger.merge(existing, incoming, nowEpochMs()).also { threads[threadId] = it }
    }

    @Synchronized
    fun setStatus(threadId: String, status: TaskThreadStatus): TaskThread {
        val existing = threads[threadId] ?: error("Unknown task thread: $threadId")
        require(status != TaskThreadStatus.ACTIVE || existing.status != TaskThreadStatus.ARCHIVED) {
            "Archived threads cannot be reactivated."
        }
        return existing.copy(status = status, updatedAtEpochMs = maxOf(nowEpochMs(), existing.updatedAtEpochMs), version = existing.version + 1).also {
            TaskContinuityValidator.validate(it)
            threads[threadId] = it
        }
    }

    @Synchronized
    fun read(threadId: String): TaskThread? = threads[threadId]

    @Synchronized
    fun all(): List<TaskThread> = threads.values.sortedWith(compareByDescending<TaskThread> { it.updatedAtEpochMs }.thenBy { it.id })

    @Synchronized
    fun replace(thread: TaskThread): TaskThread {
        TaskContinuityValidator.validate(thread)
        threads[thread.id] = thread
        return thread
    }

    @Synchronized
    fun clear() = threads.clear()

    private fun titleFor(input: TaskInput): String =
        (input.title ?: input.text ?: input.payloadRef ?: input.provenance.origin ?: "New task")
            .replace(Regex("\\s+"), " ").trim().take(120).ifBlank { "New task" }

    private fun requireKey(value: String): String = value.trim().also {
        require(it.isNotEmpty() && it.length <= 256) { "Continuity key must be 1..256 characters." }
    }

    private fun validateInput(input: TaskInput) {
        require(input.id.isSafeId()) { "Invalid task input id." }
        require(input.text == null || input.text.length <= TaskContinuityLimits.MAX_TEXT_LENGTH) { "Task input text is too large." }
        require(input.title == null || input.title.length <= TaskContinuityLimits.MAX_TITLE_LENGTH) { "Task input title is too large." }
        require(input.payloadRef == null || input.payloadRef.length <= TaskContinuityLimits.MAX_REFERENCE_LENGTH) { "Task payload reference is too large." }
        TaskContinuityValidator.validate(input.provenance)
    }
}

internal object TaskContextNormalizer {
    fun from(inputs: List<TaskInput>): TaskContext {
        val ordered = inputs.sortedWith(compareBy<TaskInput> { it.provenance.receivedAtEpochMs }.thenBy { it.id })
        val objective = ordered.firstNotNullOfOrNull { it.text?.trim()?.takeIf(String::isNotBlank) }
            ?: ordered.firstNotNullOfOrNull { it.title?.trim()?.takeIf(String::isNotBlank) }
            ?: "Continue task"
        val supporting = ordered.mapNotNull { item ->
            val text = item.text?.trim()?.takeIf(String::isNotBlank) ?: item.title?.trim()?.takeIf(String::isNotBlank)
            text?.takeIf { it != objective }
        }.distinct()
        val references = ordered.mapNotNull { it.payloadRef?.trim()?.takeIf(String::isNotBlank) }.distinct()
        val metadata = linkedMapOf<String, String>().apply {
            ordered.forEach { input ->
                input.metadata.toSortedMap().forEach { (key, value) -> putIfAbsent(key, value) }
                input.provenance.metadata.toSortedMap().forEach { (key, value) -> putIfAbsent(key, value) }
            }
        }
        return TaskContext(
            objective = objective, supportingText = supporting, references = references,
            sourceInputs = ordered.map { it.id }.distinct(),
            sourceKinds = ordered.map { it.provenance.source }.distinct(), metadata = metadata,
        )
    }
}

internal object TaskContinuityLimits {
    const val MAX_TEXT_LENGTH = 100_000
    const val MAX_TITLE_LENGTH = 500
    const val MAX_REFERENCE_LENGTH = 4_096
    const val MAX_INPUTS = 2_000
    const val MAX_MAP_ENTRIES = 128
    const val MAX_MAP_VALUE_LENGTH = 4_096
}

internal fun String.isSafeId(): Boolean = isNotBlank() && length <= 128 && none(Char::isISOControl)

internal fun stableInputFingerprint(input: TaskInput): String {
    val canonical = buildString {
        append(input.id).append('|').append(input.text.orEmpty()).append('|').append(input.title.orEmpty())
        append('|').append(input.payloadRef.orEmpty()).append('|').append(input.provenance.source.name)
        append('|').append(input.provenance.sourceId.orEmpty()).append('|').append(input.provenance.receivedAtEpochMs)
        append('|').append(input.provenance.origin.orEmpty()).append('|').append(input.provenance.mimeType.orEmpty())
        append('|').append(input.provenance.uri.orEmpty())
        input.metadata.toSortedMap().forEach { (key, value) -> append('|').append(key).append('=').append(value) }
        input.provenance.metadata.toSortedMap().forEach { (key, value) -> append('|').append(key).append('=').append(value) }
    }
    return MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray()).joinToString("") { "%02x".format(it) }
}
