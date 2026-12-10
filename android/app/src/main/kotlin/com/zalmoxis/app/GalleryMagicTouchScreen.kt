package com.zalmoxis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.util.UUID
import org.json.JSONObject
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** User-accessible Gallery Magic Touch flow, backed by the pinned InteractiveSegmenter runtime. */
@Composable
internal fun GalleryTaskWorkbench(
    models: List<LocalModel>,
    activeModelName: String?,
    localRuntime: OnDeviceInferenceRuntime?,
    onOpenModels: () -> Unit,
    onStatus: (String) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var result by remember { mutableStateOf<Bitmap?>(null) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var busy by remember { mutableStateOf(false) }
    val taps = remember { mutableStateListOf<Pair<Float, Float>>() }
    val model = remember(models) {
        models.firstOrNull {
            it.provenanceValid && it.name.equals("interactive_segmentation.task", ignoreCase = true)
        }
    }
    val mtpPreferences = remember(context) { context.getSharedPreferences("gallery_gemma4_settings", android.content.Context.MODE_PRIVATE) }
    var mtpEnabled by remember { mutableStateOf(mtpPreferences.getBoolean("mtp_enabled", true)) }
    val gemma4Active = activeModelName.orEmpty().contains("gemma-4", ignoreCase = true)

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                busy = true
                try {
                    val decoded = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { stream -> BitmapFactory.decodeStream(stream) }
                    } ?: error("The selected image could not be decoded.")
                    val bounded = withContext(Dispatchers.Default) { decoded.scaleWithin(2048) }
                    source = bounded
                    result = null
                    taps.clear()
                    onStatus("Image loaded locally. Tap the subject, then create the cutout.")
                } catch (error: Exception) {
                    onStatus(error.message ?: "Could not open that image.")
                } finally {
                    busy = false
                }
            }
        }
    }
    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri: Uri? ->
        val bitmap = result
        if (uri != null && bitmap != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
                            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                        } ?: error("Could not write the selected destination.")
                    }
                }.onSuccess { onStatus("Transparent cutout saved to the chosen location.") }
                    .onFailure { onStatus(it.message ?: "Could not save the cutout.") }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (gemma4Active) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Gemma 4 faster decoding (MTP)", style = MaterialTheme.typography.titleSmall)
                    Text("Applies to new conversations with the updated model.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = mtpEnabled, onCheckedChange = {
                    mtpEnabled = it
                    mtpPreferences.edit().putBoolean("mtp_enabled", it).apply()
                    onStatus(if (it) "Gemma 4 MTP enabled for new conversations." else "Gemma 4 MTP disabled for new conversations.")
                })
            }
        }
        Text("Magic Touch", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Interactive on-device subject cutout. The selected image and output stay on this device.",
            style = MaterialTheme.typography.bodyMedium,
        )
        if (model == null) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Magic Touch model required", style = MaterialTheme.typography.titleMedium)
                    Text("Download the 31 MB Interactive Segmentation task model from Models, then return here.")
                    Button(onClick = onOpenModels) { Text("Open Models") }
                }
            }
        } else {
            Text("Model ready · verified local install", style = MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { imagePicker.launch(arrayOf("image/*")) }, enabled = !busy) {
                Text(if (source == null) "Choose image" else "Choose another")
            }
            if (taps.isNotEmpty()) {
                OutlinedButton(onClick = { taps.clear(); result = null }, enabled = !busy) { Text("Clear taps") }
            }
        }
        source?.let { bitmap ->
            Box(
                modifier = Modifier.fillMaxWidth().height(300.dp)
                    .onSizeChanged { viewSize = it }
                    .pointerInput(bitmap, viewSize) {
                        detectTapGestures { offset ->
                            val width = viewSize.width.toFloat()
                            val height = viewSize.height.toFloat()
                            if (width > 0f && height > 0f) {
                                val scale = minOf(width / bitmap.width, height / bitmap.height)
                                val drawnWidth = bitmap.width * scale
                                val drawnHeight = bitmap.height * scale
                                val left = (width - drawnWidth) / 2f
                                val top = (height - drawnHeight) / 2f
                                if (offset.x in left..(left + drawnWidth) && offset.y in top..(top + drawnHeight)) {
                                    taps.add(((offset.x - left) / drawnWidth to (offset.y - top) / drawnHeight))
                                    result = null
                                }
                            }
                        }
                    },
            ) {
                Image(bitmap.asImageBitmap(), contentDescription = "Image for Magic Touch",
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                Canvas(Modifier.fillMaxSize()) {
                    val scale = minOf(size.width / bitmap.width, size.height / bitmap.height)
                    val drawnWidth = bitmap.width * scale
                    val drawnHeight = bitmap.height * scale
                    val left = (size.width - drawnWidth) / 2f
                    val top = (size.height - drawnHeight) / 2f
                    taps.forEach { (x, y) ->
                        drawCircle(Color(0xFF35D07F), 10f, Offset(left + x * drawnWidth, top + y * drawnHeight))
                        drawCircle(Color.White, 10f, Offset(left + x * drawnWidth, top + y * drawnHeight), style = Stroke(2f))
                    }
                }
            }
            Text("Tap the subject in the image. Add another tap if needed.", style = MaterialTheme.typography.bodySmall)
        }
        result?.let { cutout ->
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Transparent cutout", style = MaterialTheme.typography.titleMedium)
                    Image(cutout.asImageBitmap(), contentDescription = "Magic Touch result",
                        modifier = Modifier.fillMaxWidth().height(260.dp), contentScale = ContentScale.Fit)
                    Button(onClick = { savePicker.launch("zalmoxis-cutout.png") }) { Text("Save PNG") }
                }
            }
        }
        if (source != null && model != null) {
            Button(
                enabled = !busy && taps.isNotEmpty(),
                onClick = {
                    val input = source ?: return@Button
                    val taskModel = model.file
                    val tapSnapshot = taps.toList()
                    scope.launch {
                        busy = true
                        onStatus("Running Magic Touch locally…")
                        try {
                            result = withContext(Dispatchers.IO) {
                                GalleryMagicTouchRuntime.open(context, taskModel).use { it.cutout(input, tapSnapshot) }
                            }
                            onStatus("Cutout ready. Save the transparent PNG or add another tap.")
                        } catch (error: Exception) {
                            onStatus(error.message ?: "Magic Touch could not segment this image.")
                        } finally {
                            busy = false
                        }
                    }
                },
            ) {
                Text(if (busy) "Segmenting…" else "Create cutout")
            }
        }
        GallerySemanticPhotoSearch(models = models, onOpenModels = onOpenModels, onStatus = onStatus)
        GalleryDecisionLabScreen(models = models, onOpenModels = onOpenModels, onStatus = onStatus)
        GalleryAICorePromptScreen(onStatus = onStatus)
        GalleryPromptLabScreen(localRuntime = localRuntime, onOpenModels = onOpenModels, onStatus = onStatus)
        GalleryLanguagePracticeScreen(localRuntime = localRuntime, onStatus = onStatus)
        GalleryDocumentDemoScreen(
            models = models,
            activeModelName = activeModelName,
            localRuntime = localRuntime,
            onOpenModels = onOpenModels,
            onStatus = onStatus,
        )
    }
}


@Composable
private fun GallerySemanticPhotoSearch(models: List<LocalModel>, onOpenModels: () -> Unit, onStatus: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { context.getSharedPreferences("gallery_media_embeddings", android.content.Context.MODE_PRIVATE) }
    var query by remember { mutableStateOf("") }
    var indexedMedia by remember { mutableStateOf(GalleryMediaEmbeddingStore.load(prefs)) }
    var matches by remember { mutableStateOf(emptyList<Pair<GalleryIndexedMedia, Float>>()) }
    var busy by remember { mutableStateOf(false) }
    var useAicore by rememberSaveable { mutableStateOf(false) }
    val embeddingModel = remember(models) {
        models.firstOrNull {
            it.provenanceValid && it.name.equals("embeddinggemma-2-740m.litertlm", ignoreCase = true)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val selectedModel = embeddingModel
        if (uris.isNotEmpty() && selectedModel != null) {
            scope.launch {
                busy = true
                var added = 0
                try {
                    uris.forEach { uri ->
                        runCatching {
                            context.contentResolver.takePersistableUriPermission(
                                uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        }
                    }
                    val updated = withContext(Dispatchers.IO) {
                        LocalModelCatalog.verify(context, selectedModel.file)
                        GalleryUniversalEmbedder.open(context, selectedModel.file).use { embedder ->
                            val current = GalleryMediaEmbeddingStore.load(prefs).toMutableList()
                            uris.forEach { uri ->
                                if (current.none { it.uri == uri.toString() && it.positionMs == null } &&
                                    current.size < MAX_INDEXED_MEDIA
                                ) {
                                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBounded(MAX_IMAGE_BYTES) }
                                        ?: error("Could not read one of the selected images.")
                                    val vector = embedder.embedImage(bytes) ?: error("Embedding failed for a selected image.")
                                    current += GalleryIndexedMedia(uri.toString(), null, vector)
                                    added += 1
                                }
                            }
                            GalleryMediaEmbeddingStore.save(prefs, current)
                            current
                        }
                    }
                    indexedMedia = updated
                    matches = emptyList()
                    onStatus("Indexed $added new image(s) locally. ${updated.size} media items are searchable.")
                } catch (error: Exception) {
                    onStatus(error.message ?: "Photo indexing failed.")
                } finally {
                    busy = false
                }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val selectedModel = embeddingModel
        if (uri != null && selectedModel != null) {
            scope.launch {
                busy = true
                onStatus("Indexing video moments locally…")
                try {
                    runCatching {
                        context.contentResolver.takePersistableUriPermission(
                            uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }
                    val updated = withContext(Dispatchers.IO) {
                        LocalModelCatalog.verify(context, selectedModel.file)
                        GalleryUniversalEmbedder.open(context, selectedModel.file).use { embedder ->
                            val current = GalleryMediaEmbeddingStore.load(prefs).toMutableList()
                            val retriever = android.media.MediaMetadataRetriever()
                            try {
                                retriever.setDataSource(context, uri)
                                val durationMs = retriever.extractMetadata(
                                    android.media.MediaMetadataRetriever.METADATA_KEY_DURATION,
                                )?.toLongOrNull() ?: error("Could not read the selected video duration.")
                                require(durationMs > 0) { "The selected video has no readable duration." }
                                var position = 0L
                                var indexed = 0
                                while (position < durationMs && current.size < MAX_INDEXED_MEDIA) {
                                    val frame = retriever.getFrameAtTime(
                                        position * 1_000L,
                                        android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                    )
                                    if (frame != null) {
                                        try {
                                            val stream = java.io.ByteArrayOutputStream()
                                            check(frame.compress(Bitmap.CompressFormat.JPEG, 82, stream))
                                            val vector = embedder.embedImage(stream.toByteArray())
                                                ?: error("Could not embed a video frame.")
                                            current += GalleryIndexedMedia(uri.toString(), position, vector)
                                            indexed += 1
                                        } finally {
                                            frame.recycle()
                                        }
                                    }
                                    position += VIDEO_FRAME_INTERVAL_MS
                                }
                                check(indexed > 0) { "No video frames could be decoded." }
                                GalleryMediaEmbeddingStore.save(prefs, current)
                                current
                            } finally {
                                retriever.release()
                            }
                        }
                    }
                    indexedMedia = updated
                    matches = emptyList()
                    onStatus("Indexed video moments locally. Search by describing a scene or object.")
                } catch (error: Exception) {
                    onStatus(error.message ?: "Video moment indexing failed.")
                } finally {
                    busy = false
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Semantic media search", style = MaterialTheme.typography.titleLarge)
        Text(
            "Index selected photos and video frames with EmbeddingGemma-2, then search by meaning. The index, vectors, and media access stay on this device.",
            style = MaterialTheme.typography.bodyMedium,
        )
        if (embeddingModel == null) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Download EmbeddingGemma-2 740M from Models to enable local media search.",
                    style = MaterialTheme.typography.bodySmall)
                Button(onClick = onOpenModels) { Text("Open Models") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !busy && embeddingModel != null && indexedMedia.size < MAX_INDEXED_MEDIA,
                onClick = { photoPicker.launch(arrayOf("image/*")) },
            ) { Text("Add photos") }
            OutlinedButton(
                enabled = !busy && embeddingModel != null && indexedMedia.size < MAX_INDEXED_MEDIA,
                onClick = { videoPicker.launch(arrayOf("video/*")) },
            ) { Text("Index video") }
        }
        if (indexedMedia.isNotEmpty()) {
            OutlinedButton(
                enabled = !busy,
                onClick = {
                    prefs.edit().remove(GalleryMediaEmbeddingStore.KEY).apply()
                    indexedMedia.map { it.uri }.distinct().forEach { uriText ->
                        runCatching {
                            context.contentResolver.releasePersistableUriPermission(
                                Uri.parse(uriText), android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        }
                    }
                    indexedMedia = emptyList()
                    matches = emptyList()
                    onStatus("The local media index and its persisted media access were cleared.")
                },
            ) { Text("Clear local index") }
        }
        Text("${indexedMedia.size} of $MAX_INDEXED_MEDIA media frames indexed", style = MaterialTheme.typography.bodySmall)
        androidx.compose.material3.OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Describe the photo or video moment") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            singleLine = true,
        )
        Button(
            enabled = !busy && embeddingModel != null && indexedMedia.isNotEmpty() && query.isNotBlank(),
            onClick = {
                val selectedModel = embeddingModel ?: return@Button
                val textQuery = query.trim()
                scope.launch {
                    busy = true
                    try {
                        val ranked = withContext(Dispatchers.IO) {
                            LocalModelCatalog.verify(context, selectedModel.file)
                            val textVector = GalleryUniversalEmbedder.open(context, selectedModel.file).use {
                                it.embedText(textQuery)
                            } ?: error("The selected text could not be embedded.")
                            GalleryMediaEmbeddingStore.load(prefs)
                                .mapNotNull { item ->
                                    val score = GalleryMediaEmbeddingStore.cosine(textVector, item.vector)
                                    if (score.isFinite()) item to score else null
                                }
                                .sortedByDescending { it.second }
                                .take(20)
                        }
                        matches = ranked
                        onStatus("Semantic search completed locally. Showing ${ranked.size} best matches.")
                    } catch (error: Exception) {
                        onStatus(error.message ?: "Semantic media search failed.")
                    } finally {
                        busy = false
                    }
                }
            },
        ) { Text(if (busy) "Searching…" else "Search media") }
        matches.forEachIndexed { index, (item, score) ->
            val position = item.positionMs
            val label = if (position == null) "Photo" else "Video · ${position / 60_000}:${((position / 1_000) % 60).toString().padStart(2, '0')}"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${index + 1}. $label · ${"%.3f".format(score)}",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                )
                androidx.compose.material3.TextButton(onClick = {
                    runCatching {
                        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                            setDataAndType(Uri.parse(item.uri), if (position == null) "image/*" else "video/*")
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(intent)
                    }.onFailure { onStatus("No app could open this media item.") }
                }) { Text("Open") }
            }
        }
    }
}


@Composable
private fun GalleryAICorePromptScreen(onStatus: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var prompt by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Gemini Nano through AICore", style = MaterialTheme.typography.titleLarge)
        Text(
            "Optional system-managed on-device generation. Availability depends on Android, the device, Google AICore, and whether this app is allowed to use the service.",
            style = MaterialTheme.typography.bodyMedium,
        )
        androidx.compose.material3.OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it.take(GalleryAICoreRuntime.MAX_PROMPT_CHARS) },
            label = { Text("Prompt") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            minLines = 2,
        )
        Button(
            enabled = !busy && prompt.isNotBlank(),
            onClick = {
                val request = prompt.trim()
                scope.launch {
                    busy = true
                    answer = ""
                    try {
                        answer = withContext(Dispatchers.IO) {
                            GalleryAICoreRuntime.open(context).use { runtime ->
                                runtime.prepare { message -> onStatus(message) }
                                runtime.generate(request)
                            }
                        }
                        onStatus("AICore generation completed. This system-managed model is separate from downloaded Gallery models.")
                    } catch (error: Exception) {
                        onStatus(error.message ?: "Gemini Nano through AICore is unavailable here.")
                    } finally {
                        busy = false
                    }
                }
            },
        ) { Text(if (busy) "Preparing AICore…" else "Run on-device prompt") }
        if (answer.isNotBlank()) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("Gemini Nano response", style = MaterialTheme.typography.titleMedium)
                    Text(answer, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}


@Composable
private fun GalleryPromptLabScreen(
    localRuntime: OnDeviceInferenceRuntime?,
    onOpenModels: () -> Unit,
    onStatus: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var prompt by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Prompt Lab", style = MaterialTheme.typography.titleLarge)
        Text(
            "Run an isolated prompt with the currently loaded local chat model. Results are not saved to chat history.",
            style = MaterialTheme.typography.bodyMedium,
        )
        if (localRuntime == null) {
            Text("Load a chat model from Models to run a prompt.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = onOpenModels) { Text("Open Models") }
        }
        androidx.compose.material3.OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it.take(8_000) },
            label = { Text("Prompt") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            minLines = 2,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = localRuntime != null && !busy && prompt.isNotBlank(),
                onClick = {
                    val runtime = localRuntime ?: return@Button
                    val submitted = prompt.trim()
                    answer = ""
                    busy = true
                    job = scope.launch {
                        try {
                            answer = withContext(Dispatchers.IO) {
                                val result = StringBuilder()
                                runtime.stream(submitted).collect { piece ->
                                    if (result.length < 24_000) result.append(piece.take(24_000 - result.length))
                                }
                                result.toString()
                            }
                            onStatus("Prompt Lab finished with the loaded local model.")
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            onStatus("Prompt Lab run stopped.")
                            throw cancelled
                        } catch (error: Exception) {
                            onStatus(error.message ?: "Prompt Lab could not run this prompt.")
                        } finally {
                            busy = false
                            job = null
                        }
                    }
                },
            ) { Text(if (busy) "Running…" else "Run prompt") }
            if (busy) OutlinedButton(onClick = { job?.cancel() }) { Text("Stop") }
        }
        if (answer.isNotBlank()) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("Local result", style = MaterialTheme.typography.titleMedium)
                    Text(answer, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun GalleryLanguagePracticeScreen(localRuntime: OnDeviceInferenceRuntime?, onStatus: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val languageOptions = remember {
        listOf(
            "en" to ("English" to "en-US"),
            "zh" to ("Chinese" to "zh-CN"),
            "fr" to ("French" to "fr-FR"),
            "es" to ("Spanish" to "es-ES"),
            "ko" to ("Korean" to "ko-KR"),
            "hi" to ("Hindi" to "hi-IN"),
            "ja" to ("Japanese" to "ja-JP"),
            "de" to ("German" to "de-DE"),
            "it" to ("Italian" to "it-IT"),
            "pt" to ("Portuguese" to "pt-BR"),
            "th" to ("Thai" to "th-TH"),
            "vi" to ("Vietnamese" to "vi-VN"),
            "ar" to ("Arabic" to "ar-SA"),
            "ru" to ("Russian" to "ru-RU"),
        )
    }
    var selectedTag by remember { mutableStateOf("en-US") }
    var nativeTag by remember { mutableStateOf(
        languageOptions.firstOrNull { it.second.second.substringBefore('-').equals(java.util.Locale.getDefault().language, true) }
            ?.second?.second ?: "en-US",
    ) }
    var menuOpen by remember { mutableStateOf(false) }
    var nativeMenuOpen by remember { mutableStateOf(false) }
    var phrase by remember { mutableStateOf("") }
    var partial by remember { mutableStateOf("") }
    var transcript by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var voiceReady by remember { mutableStateOf(false) }
    var speechOutput by remember { mutableStateOf<OfflineSpeechOutput?>(null) }
    var speechOutputLocale by remember { mutableStateOf<String?>(null) }
    var speechInput by remember { mutableStateOf<OnDeviceSpeechInput?>(null) }
    var teacherImage by remember { mutableStateOf<Bitmap?>(null) }
    var teacherImageFile by remember { mutableStateOf<File?>(null) }
    var teacherReply by remember { mutableStateOf("") }
    var teacherBusy by remember { mutableStateOf(false) }
    val vocabularyPrefs = remember(context) { context.getSharedPreferences("gallery_language_cards", android.content.Context.MODE_PRIVATE) }
    var savedCards by remember { mutableStateOf(runCatching {
        val array = org.json.JSONArray(vocabularyPrefs.getString("cards", "[]"))
        (0 until minOf(array.length(), 100)).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
    }.getOrDefault(emptyList())) }
    val selectedLanguage = languageOptions.first { it.second.second == selectedTag }

    fun saveTeacherImage(bitmap: Bitmap): File {
        val target = File(context.cacheDir, "language-teacher-${UUID.randomUUID()}.jpg")
        target.outputStream().use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)) { "Could not prepare the selected photo." }
        }
        teacherImageFile?.delete()
        teacherImageFile = target
        teacherImage = bitmap
        return target
    }

    val teacherPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            runCatching {
                val bitmap = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                        ?: error("Could not read the selected photo.")
                }.scaleWithin(1024)
                saveTeacherImage(bitmap)
            }.onSuccess { onStatus("Photo attached for a local language lesson.") }
                .onFailure { onStatus(it.message ?: "Could not load the lesson photo.") }
        }
    }
    val teacherCamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) runCatching { saveTeacherImage(bitmap) }
            .onSuccess { onStatus("Photo captured locally for a language lesson.") }
            .onFailure { onStatus(it.message ?: "Could not prepare the camera photo.") }
    }

    val microphonePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val listener = OnDeviceSpeechInput(
                context = context,
                languageTag = selectedTag,
                onResult = { recognized ->
                    transcript = recognized
                    phrase = recognized
                    partial = ""
                    listening = false
                    speechInput = null
                },
                onPartial = { partial = it },
                onError = { message ->
                    partial = ""
                    listening = false
                    speechInput = null
                    onStatus(message)
                },
            )
            speechInput = listener
            listening = true
            listener.start()
        } else {
            onStatus("Microphone permission was denied; language practice remains available by text and speech output.")
        }
    }

    androidx.compose.runtime.DisposableEffect(speechInput) {
        onDispose { speechInput?.close() }
    }
    androidx.compose.runtime.DisposableEffect(speechOutput) {
        onDispose { speechOutput?.close() }
    }
    androidx.compose.runtime.DisposableEffect(teacherImageFile) {
        val file = teacherImageFile
        onDispose { file?.delete() }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Language practice", style = MaterialTheme.typography.titleLarge)
        Text(
            "Practice spoken phrases in the Gallery language set. Speech recognition and read-aloud availability depends on the selected locale and the device’s installed engines.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text("Choose the language you are learning. A loaded local chat model can teach from text, speech, or a photo; outputs stay on this device.",
            style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.foundation.layout.Box {
            androidx.compose.material3.OutlinedButton(onClick = { menuOpen = true }, enabled = !listening) {
                Text("${selectedLanguage.second.first} · ${selectedTag}")
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                languageOptions.forEach { (_, language) ->
                    DropdownMenuItem(
                        text = { Text("${language.first} · ${language.second}") },
                        onClick = {
                            speechInput?.close()
                            speechInput = null
                            listening = false
                            transcript = ""
                            partial = ""
                            selectedTag = language.second
                            menuOpen = false
                            voiceReady = false
                        },
                    )
                }
            }
            }
            androidx.compose.foundation.layout.Box {
                androidx.compose.material3.OutlinedButton(onClick = { nativeMenuOpen = true }, enabled = !listening) {
                    Text("Explain in · ${languageOptions.first { it.second.second == nativeTag }.second.first}")
                }
                DropdownMenu(expanded = nativeMenuOpen, onDismissRequest = { nativeMenuOpen = false }) {
                    languageOptions.forEach { (_, language) ->
                        DropdownMenuItem(
                            text = { Text("${language.first} · ${language.second}") },
                            onClick = { nativeTag = language.second; nativeMenuOpen = false },
                        )
                    }
                }
            }
        }
        androidx.compose.material3.OutlinedTextField(
            value = phrase,
            onValueChange = { phrase = it.take(1_000) },
            label = { Text("Phrase to practice in ${selectedLanguage.second.first}") },
            modifier = Modifier.fillMaxWidth(),
            enabled = !listening,
            minLines = 2,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = phrase.isNotBlank() && !listening,
                onClick = {
                    scope.launch {
                        try {
                            val locale = java.util.Locale.forLanguageTag(selectedTag)
                            var output = speechOutput
                            if (output == null) {
                                output = OfflineSpeechOutput(
                                    context = context,
                                    locale = locale,
                                    mode = VoiceMode.AUTO,
                                    onState = { ready, message ->
                                        voiceReady = ready
                                        onStatus(message)
                                    },
                                )
                                speechOutput = output
                                speechOutputLocale = selectedTag
                            } else if (speechOutputLocale != selectedTag) {
                                output.changeLanguage(locale)
                                speechOutputLocale = selectedTag
                            }
                            if (output.awaitReady()) {
                                output.speak(phrase)
                                voiceReady = true
                                onStatus("Playing this phrase through an available offline voice.")
                            } else {
                                onStatus("No offline speech voice is available for this language on this device.")
                            }
                        } catch (error: Exception) {
                            onStatus(error.message ?: "Could not prepare an offline voice for this language.")
                        }
                    }
                },
            ) { Text(if (voiceReady) "Speak phrase" else "Prepare offline voice") }
            Button(
                enabled = !listening,
                onClick = {
                    microphonePermission.launch(android.Manifest.permission.RECORD_AUDIO)
                },
            ) { Text("Try saying it") }
            OutlinedButton(onClick = { teacherCamera.launch(null) }, enabled = !teacherBusy && !listening) { Text("Take photo") }
            OutlinedButton(onClick = { teacherPhotoPicker.launch(arrayOf("image/*")) }, enabled = !teacherBusy && !listening) { Text("Choose photo") }
            if (listening) {
                OutlinedButton(
                    onClick = {
                        speechInput?.cancel()
                        speechInput = null
                        listening = false
                        partial = ""
                    },
                ) { Text("Stop") }
            }
        }
        teacherImage?.let { bitmap ->
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Lesson photo · stored temporarily on this device", style = MaterialTheme.typography.labelMedium)
                    Image(bitmap.asImageBitmap(), contentDescription = "Language lesson photo",
                        modifier = Modifier.fillMaxWidth().height(180.dp), contentScale = ContentScale.Fit)
                    OutlinedButton(onClick = { teacherImageFile?.delete(); teacherImageFile = null; teacherImage = null }) {
                        Text("Remove photo")
                    }
                }
            }
        }
        Button(
            enabled = !teacherBusy && !listening && phrase.isNotBlank() && localRuntime != null,
            onClick = {
                val runtime = localRuntime ?: return@Button
                val target = selectedLanguage.second.first
                val prompt = """
                    You are a patient language teacher. The learner is studying $target ($selectedTag).
                    Teach from the learner's phrase below and, when provided, the attached photo.
                    Reply in this exact order with short, clear sections:
                    1. Natural response in $target.
                    2. Correction: repeat the phrase naturally and explain one useful correction in ${languageOptions.first { it.second.second == nativeTag }.second.first}.
                    3. Vocabulary card: one useful $target word or phrase, its meaning in the learner's device language, and a short example in $target.
                    Learner phrase: ${phrase.trim().take(1000)}
                """.trimIndent()
                scope.launch {
                    teacherBusy = true
                    teacherReply = ""
                    try {
                        runtime.stream(prompt, imageFile = teacherImageFile).collect { piece ->
                            teacherReply += piece
                        }
                        if (teacherReply.isBlank()) error("The local model returned an empty lesson.")
                        onStatus("Local language lesson completed.")
                    } catch (error: Exception) {
                        onStatus(error.message ?: "Could not run a lesson with the loaded local model.")
                    } finally {
                        teacherBusy = false
                    }
                }
            },
        ) { Text(if (teacherBusy) "Teaching locally…" else "Ask local teacher") }
        if (localRuntime == null) Text("Load a compatible local chat model to use the AI teacher.", style = MaterialTheme.typography.bodySmall)
        if (teacherReply.isNotBlank()) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your lesson", style = MaterialTheme.typography.titleMedium)
                    Text(teacherReply, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            scope.launch {
                                val locale = java.util.Locale.forLanguageTag(selectedTag)
                                var output = speechOutput
                                if (output == null) {
                                    output = OfflineSpeechOutput(context, locale, mode = VoiceMode.AUTO) { ready, message ->
                                        voiceReady = ready
                                        onStatus(message)
                                    }
                                    speechOutput = output
                                    speechOutputLocale = selectedTag
                                } else if (speechOutputLocale != selectedTag) {
                                    output.changeLanguage(locale)
                                    speechOutputLocale = selectedTag
                                }
                                if (output.awaitReady()) output.speak(teacherReply)
                                else onStatus("No offline voice is installed for this language on this device.")
                            }
                        }) { Text("Read lesson aloud") }
                        OutlinedButton(onClick = {
                            val updated = (listOf(teacherReply.trim()) + savedCards).take(100)
                            vocabularyPrefs.edit().putString("cards", org.json.JSONArray(updated).toString()).apply()
                            savedCards = updated
                            onStatus("Vocabulary card saved on this device.")
                        }) { Text("Save vocabulary card") }
                    }
                }
            }
        }
        if (savedCards.isNotEmpty()) {
            Text("Saved vocabulary cards", style = MaterialTheme.typography.titleMedium)
            savedCards.take(3).forEach { card ->
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text(card, Modifier.fillMaxWidth().padding(10.dp), maxLines = 6)
                }
            }
        }
        if (partial.isNotBlank()) Text("Listening: $partial", style = MaterialTheme.typography.bodySmall)
        if (transcript.isNotBlank()) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Recognized phrase", style = MaterialTheme.typography.titleMedium)
                    Text(transcript, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Text(
            "Phone camera, photo, text, mic, offline voice, local teacher responses, and saved vocabulary cards are supported. XR glasses hand-off still requires compatible glasses hardware and system services.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun GalleryDecisionLabScreen(
    models: List<LocalModel>,
    onOpenModels: () -> Unit,
    onStatus: (String) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var domain by remember { mutableStateOf("Message triage") }
    var question by remember { mutableStateOf("Which category best describes this text?") }
    var input by remember { mutableStateOf("") }
    var optionsText by remember { mutableStateOf("support; sales; other") }
    var output by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var useAicore by rememberSaveable { mutableStateOf(false) }
    val embeddingModel = remember(models) {
        models.firstOrNull {
            it.provenanceValid && it.name.equals("embeddinggemma-2-740m.litertlm", ignoreCase = true)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Decision Lab", style = MaterialTheme.typography.titleLarge)
        Text(
            "Run a bounded, structured decision locally with EmbeddingGemma-2 or system-managed Gemini Nano through AICore.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (useAicore) {
                OutlinedButton(onClick = { useAicore = false }, enabled = !busy) { Text("EmbeddingGemma") }
                Button(onClick = { useAicore = true }, enabled = !busy) { Text("Gemini Nano · AICore") }
            } else {
                Button(onClick = { useAicore = false }, enabled = !busy) { Text("EmbeddingGemma") }
                OutlinedButton(onClick = { useAicore = true }, enabled = !busy) { Text("Gemini Nano · AICore") }
            }
        }
        if (!useAicore && embeddingModel == null) {
            Text("Download EmbeddingGemma-2 740M from Models to use its open-weight decision runtime.",
                style = MaterialTheme.typography.bodySmall)
            Button(onClick = onOpenModels) { Text("Open Models") }
        }
        if (useAicore) {
            Text("AICore availability depends on the device, Android build, and Google Play services. This engine downloads its system model when available.",
                style = MaterialTheme.typography.bodySmall)
        }
        androidx.compose.material3.OutlinedTextField(
            value = domain, onValueChange = { domain = it.take(300) },
            label = { Text("Decision context") }, modifier = Modifier.fillMaxWidth(), enabled = !busy,
        )
        androidx.compose.material3.OutlinedTextField(
            value = question, onValueChange = { question = it.take(160) },
            label = { Text("Question") }, modifier = Modifier.fillMaxWidth(), enabled = !busy,
        )
        androidx.compose.material3.OutlinedTextField(
            value = optionsText, onValueChange = { optionsText = it.take(800) },
            label = { Text("Choices (separated by semicolons)") },
            modifier = Modifier.fillMaxWidth(), enabled = !busy,
        )
        androidx.compose.material3.OutlinedTextField(
            value = input, onValueChange = { input = it.take(2000) },
            label = { Text("Text to evaluate") }, modifier = Modifier.fillMaxWidth(),
            enabled = !busy, minLines = 3,
        )
        Button(
            enabled = !busy && (useAicore || embeddingModel != null) && input.isNotBlank() && question.isNotBlank(),
            onClick = {
                val labels = optionsText.split(';').map(String::trim).filter(String::isNotBlank).distinct().take(8)
                if (labels.size < 2) {
                    onStatus("Decision Lab needs at least two distinct choices.")
                    return@Button
                }
                val request = JSONObject().apply {
                    if (domain.isNotBlank()) put("domain_context", domain.trim().take(300))
                    put("questions", JSONObject().put("decision", JSONObject().apply {
                        put("type", "choice")
                        put("prompt", question.trim().take(160))
                        put("choices", org.json.JSONArray().apply {
                            labels.forEachIndexed { index, label ->
                                put(JSONObject().put("key", "choice_${index + 1}").put("description", label.take(160)))
                            }
                        })
                    }))
                }.toString(2)
                val textInput = input.trim().take(2000)
                scope.launch {
                    busy = true
                    output = ""
                    try {
                        output = if (useAicore) {
                            GalleryAICoreDecisionRuntime.evaluate(
                                state = listOf(domain.trim().take(300), textInput).filter(String::isNotBlank).joinToString("\\n"),
                                question = question.trim().take(160),
                                labels = labels,
                            )
                        } else {
                            withContext(Dispatchers.IO) {
                                val selected = embeddingModel ?: error("Download EmbeddingGemma-2 from Models first.")
                                LocalModelCatalog.verify(context, selected.file)
                                val options = com.google.mediapipe.tasks.decision.DecisionMakerOptions.builder()
                                    .setModelPath(selected.file.absolutePath)
                                    .setMaxNumTokens(256)
                                    .setDelegate(com.google.mediapipe.tasks.decision.DecisionMakerDelegate.GPU)
                                    .build()
                                val maker = runCatching {
                                    com.google.mediapipe.tasks.decision.DecisionMaker.createFromOptions(context, options)
                                }.getOrElse {
                                    val cpuOptions = com.google.mediapipe.tasks.decision.DecisionMakerOptions.builder()
                                        .setModelPath(selected.file.absolutePath)
                                        .setMaxNumTokens(256)
                                        .setDelegate(com.google.mediapipe.tasks.decision.DecisionMakerDelegate.CPU)
                                        .build()
                                    com.google.mediapipe.tasks.decision.DecisionMaker.createFromOptions(context, cpuOptions)
                                }
                                try {
                                    maker.prewarmJson(request)
                                    maker.evaluateJson(
                                        com.google.mediapipe.tasks.decision.DecisionContext(text = textInput),
                                        request,
                                    ).take(16_000)
                                } finally {
                                    maker.close()
                                }
                            }
                        }
                        onStatus(if (useAicore) "AICore Decision Lab finished locally. Review calibrated probabilities below." else "MediaPipe Decision Lab finished locally. Review its structured output below.")
                    } catch (error: Exception) {
                        onStatus(error.message ?: "Decision Lab could not evaluate this input.")
                    } finally {
                        busy = false
                    }
                }
            },
        ) { Text(if (busy) "Evaluating…" else "Evaluate locally") }
        if (output.isNotBlank()) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Structured result", style = MaterialTheme.typography.titleMedium)
                    Text(output, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}


private data class GalleryIndexedMedia(
    val uri: String,
    val positionMs: Long?,
    val vector: FloatArray,
)

private object GalleryMediaEmbeddingStore {
    const val KEY = "embeddinggemma_media_index_v1"

    fun load(prefs: android.content.SharedPreferences): List<GalleryIndexedMedia> =
        runCatching {
            val root = org.json.JSONArray(prefs.getString(KEY, "[]"))
            (0 until minOf(root.length(), MAX_INDEXED_MEDIA)).mapNotNull { index ->
                val item = root.optJSONObject(index) ?: return@mapNotNull null
                val uri = item.optString("uri").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val values = item.optJSONArray("vector") ?: return@mapNotNull null
                if (values.length() !in 1..4096) return@mapNotNull null
                val position = item.optLong("positionMs", -1L).takeIf { it >= 0L }
                FloatArray(values.length()) { values.optDouble(it).toFloat() }
                    .takeIf { vector -> vector.all { it.isFinite() } }
                    ?.let { GalleryIndexedMedia(uri, position, it) }
            }
        }.getOrDefault(emptyList())

    fun save(prefs: android.content.SharedPreferences, entries: List<GalleryIndexedMedia>) {
        val root = org.json.JSONArray()
        entries.take(MAX_INDEXED_MEDIA).forEach { media ->
            val values = org.json.JSONArray()
            media.vector.forEach { values.put(it.toDouble()) }
            root.put(org.json.JSONObject().put("uri", media.uri).put("positionMs", media.positionMs ?: -1L).put("vector", values))
        }
        prefs.edit().putString(KEY, root.toString()).apply()
    }

    fun cosine(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return Float.NaN
        var dot = 0.0
        var aa = 0.0
        var bb = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            aa += a[i] * a[i]
            bb += b[i] * b[i]
        }
        if (aa <= 0.0 || bb <= 0.0) return Float.NaN
        return (dot / kotlin.math.sqrt(aa * bb)).toFloat()
    }
}

private fun java.io.InputStream.readBounded(maxBytes: Int): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    var total = 0
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        total += count
        require(total <= maxBytes) { "Selected image exceeds the local indexing size limit." }
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}

private const val MAX_INDEXED_MEDIA = 100
private const val VIDEO_FRAME_INTERVAL_MS = 3_000L
private const val MAX_IMAGE_BYTES = 24 * 1024 * 1024


private fun Bitmap.scaleWithin(maxDimension: Int): Bitmap {
    val longest = maxOf(width, height)
    if (longest <= maxDimension) return this
    val scale = maxDimension.toFloat() / longest
    return Bitmap.createScaledBitmap(this, (width * scale).toInt().coerceAtLeast(1),
        (height * scale).toInt().coerceAtLeast(1), true).also { if (it !== this) recycle() }
}
