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
    Text("Background assistance")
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
