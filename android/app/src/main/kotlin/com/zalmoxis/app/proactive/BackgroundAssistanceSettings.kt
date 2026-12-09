package com.zalmoxis.app.proactive

import android.Manifest
import android.os.Build
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

@Composable
internal fun BackgroundAssistanceSettings() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(BackgroundCommitmentWorker.enabled(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        BackgroundCommitmentWorker.setEnabled(context, granted)
        enabled = granted
    }
    var settings by remember { mutableStateOf(ProactivePreferences.load(context)) }
    Text("Background assistance")
    Text("Last background decision: " + settings.lastPulseSummary.ifBlank { "No recorded check yet" })
    Button(onClick = { settings = ProactivePreferences.load(context) }) { Text("Refresh background status") }
    androidx.compose.material3.Switch(checked = settings.quietHoursEnabled, onCheckedChange = { value ->
        settings = ProactivePreferences.load(context).copy(quietHoursEnabled = value)
        ProactivePreferences.save(context, settings)
    })
    Text("Quiet hours: " + if (settings.quietHoursEnabled) "Enabled, 22:00–07:00 by default" else "Disabled")

    Text("Checks confirmed personal commitments approximately every 30 minutes, subject to Android scheduling, battery limits and quiet hours. No network access or automatic external actions.")
    Button(onClick = {
        if (enabled) {
            BackgroundCommitmentWorker.setEnabled(context, false)
            enabled = false
        } else if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            BackgroundCommitmentWorker.setEnabled(context, true)
            enabled = true
        }
    }) { Text(if (enabled) "Pause background reminders" else "Enable background reminders") }
}
