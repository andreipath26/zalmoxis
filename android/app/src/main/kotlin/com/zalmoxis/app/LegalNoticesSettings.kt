package com.zalmoxis.app

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun LegalNoticesSettings() {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf("THIRD_PARTY_NOTICES.md") }
    var content by remember { mutableStateOf("") }
    val documents = remember {
        listOf("LICENSE", "THIRD_PARTY_NOTICES.md", "LICENSES/Apache-2.0.txt",
            "LICENSES/ZALMOXIS-PROPRIETARY.txt", "android/VOICE_MODEL_ATTRIBUTION.md") +
            runCatching { context.assets.list("legal/LICENSES/third-party").orEmpty()
                .sorted().map { "LICENSES/third-party/$it" } }.getOrDefault(emptyList())
    }
    LaunchedEffect(expanded, selected) {
        if (expanded) {
            content = "Loading notice…"
            content = withContext(Dispatchers.IO) {
                try { context.assets.open("legal/$selected").bufferedReader().use { it.readText() } }
                catch (_: java.io.IOException) { "Notice unavailable in this build. Commercial clearance is not established." }
            }
        }
    }
    Column {
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Hide licenses and notices" else "Licenses and third-party notices")
        }
        if (expanded) {
            Text("Preliminary notices. Model and external service terms are separate.",
                style = MaterialTheme.typography.bodySmall)
            documents.forEach { path ->
                TextButton(onClick = { selected = path }) { Text(path.substringAfterLast('/')) }
            }
            Text(content, style = MaterialTheme.typography.bodySmall)
            Text("Model catalog license references", style = MaterialTheme.typography.titleMedium)
            ModelCatalog.entries.forEach { entry ->
                Text("${entry.displayName}: ${entry.licenseName}\n${entry.licenseUrl}",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
