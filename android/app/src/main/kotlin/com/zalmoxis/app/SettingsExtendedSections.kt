package com.zalmoxis.app

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.zalmoxis.app.proactive.ProactivePreferences
import com.zalmoxis.app.proactive.ProactiveSettings
import com.zalmoxis.app.security.ScopedDelegationStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

internal data class PermissionStatus(val label: String, val state: String)

internal fun permissionStatus(context: Context, permission: String, label: String): PermissionStatus {
    val requested = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions?.contains(permission) == true
    }.getOrDefault(false)
    val granted = requested &&
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    return PermissionStatus(label, permissionStateLabel(requested, granted))
}

internal fun permissionStateLabel(requested: Boolean, granted: Boolean): String = when {
    !requested -> "Not requested by this build"
    granted -> "Allowed"
    else -> "Not allowed"
}

internal fun settingsSizeLabel(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
}

@Composable
internal fun ModelIntelligenceSettings(onModels: () -> Unit) {
    val context = LocalContext.current
    var models by remember { mutableStateOf<List<LocalModel>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(context) {
        loading = true
        models = withContext(Dispatchers.IO) { runCatching { LocalModelCatalog.list(context) }.getOrDefault(emptyList()) }
        loading = false
    }
    Text("On-device inference", style = MaterialTheme.typography.titleMedium)
    Text("Model availability, license receipts, and provenance are managed by the model catalog. Remote providers are configured separately in Connections.")
    when {
        loading -> Text("Checking installed model files…")
        models.isEmpty() -> Text("No supported local model files are installed.")
        else -> models.forEach { model ->
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(model.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    "${settingsSizeLabel(model.sizeBytes)} · ${model.licenseStatus} · " +
                        if (model.provenanceValid) model.sourceDescription else "Provenance invalid; reimport required",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    Button(onClick = onModels) { Text("Open models and downloads") }
    Text("This list reports installed files. It does not claim that a model is currently loaded or available for inference.")
}

@Composable
internal fun ResearchControlsSettings(onResearch: () -> Unit) {
    val context = LocalContext.current
    var publicResearch by remember(context) { mutableStateOf(ReachPolicy.publicEnabled(context)) }
    var automaticResearch by remember(context) { mutableStateOf(ReachPolicy.automaticEnabled(context)) }
    var backgroundResearch by remember(context) { mutableStateOf(ReachPolicy.backgroundEnabled(context)) }
    var multilingualResearch by remember(context) { mutableStateOf(ReachPolicy.multilingualEnabled(context)) }
    Text("Public internet research", style = MaterialTheme.typography.titleMedium)
    SettingSwitch("Allow public research", "Required before the app can search or read public sources.", publicResearch) { enabled ->
        publicResearch = enabled
        ReachPolicy.setPublic(context, enabled)
        if (!enabled) {
            automaticResearch = false
            backgroundResearch = false
            ReachPolicy.setAutomatic(context, false)
            ReachPolicy.setBackground(context, false)
            ReachWatch.stop(context)
        }
    }
    SettingSwitch("Suggest research from Chat", "May route supported questions to public sources.", automaticResearch, publicResearch) {
        automaticResearch = it
        ReachPolicy.setAutomatic(context, it)
    }
    SettingSwitch("Scheduled background research", "Allows configured research watches to run in the background.", backgroundResearch, publicResearch) {
        backgroundResearch = it
        ReachPolicy.setBackground(context, it)
        if (!it) ReachWatch.stop(context)
    }
    SettingSwitch("Multilingual search", "Includes multilingual search adapters where supported.", multilingualResearch, publicResearch) {
        multilingualResearch = it
        ReachPolicy.setMultilingual(context, it)
    }
    Button(onClick = onResearch) { Text("Open Research workspace") }
    Text("Public results are untrusted evidence. Enabling research does not authorize actions or promote claims to verified memory.")
}

@Composable
internal fun PrivacySecuritySettings() {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var grants by remember(context, refresh) { mutableStateOf(ScopedDelegationStore(context).listGrants()) }
    var revokeAllDialog by remember { mutableStateOf(false) }
    val permissions = remember(context, refresh) {
        buildList {
            add(permissionStatus(context, Manifest.permission.RECORD_AUDIO, "Microphone"))
            add(permissionStatus(context, Manifest.permission.CAMERA, "Camera"))
            add(permissionStatus(context, Manifest.permission.READ_CALENDAR, "Calendar"))
            if (Build.VERSION.SDK_INT >= 33) add(permissionStatus(context, Manifest.permission.POST_NOTIFICATIONS, "Notifications"))
        }
    }
    Text("Android permissions", style = MaterialTheme.typography.titleMedium)
    permissions.forEach { status ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(status.label)
            Text(status.state, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    OutlinedButton(onClick = { refresh++ }) { Text("Refresh permission status") }
    Button(onClick = { openSettingsIntent(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }) {
        Text("Open app permissions")
    }
    Text("Accessibility automation and notification-listener access remain disabled by this app build. Android permissions are never granted here.")
    Text("Scoped authorizations", style = MaterialTheme.typography.titleMedium)
    val active = grants.filter { it.isActive() }
    if (active.isEmpty()) Text("No active scoped authorizations.")
    active.forEach { grant ->
        Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            Text(grant.capability.label, style = MaterialTheme.typography.titleSmall)
            Text(
                "${grant.scopeLabel} · expires ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(grant.expiresAtMillis))}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = {
                grants = ScopedDelegationStore(context).revokeGrant(grant.grantId)
            }) { Text("Revoke authorization") }
        }
    }
    if (active.isNotEmpty()) {
        OutlinedButton(onClick = { revokeAllDialog = true }) { Text("Revoke all active authorizations") }
    }
    if (revokeAllDialog) AlertDialog(
        onDismissRequest = { revokeAllDialog = false },
        title = { Text("Revoke all authorizations?") },
        text = { Text("This immediately disables every stored scoped authorization. Future actions will require fresh authorization.") },
        confirmButton = {
            TextButton(onClick = {
                grants = ScopedDelegationStore(context).revokeAll()
                revokeAllDialog = false
            }) { Text("Revoke all") }
        },
        dismissButton = { TextButton(onClick = { revokeAllDialog = false }) { Text("Cancel") } },
    )
    Text("High-risk actions such as money transfers, permission grants, credential export, and sensitive publishing always require fresh user authorization.")
}

@Composable
internal fun StorageDataSettings(onModels: () -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var sizes by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var modelCount by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(context, refresh) {
        val result = withContext(Dispatchers.IO) {
            val catalog = runCatching { LocalModelCatalog.list(context) }.getOrDefault(emptyList())
            mapOf(
                "Temporary cache" to settingsDirectoryBytes(context.cacheDir),
                "App data files" to settingsDirectoryBytes(context.filesDir),
                "Databases" to settingsDirectoryBytes(File(context.applicationInfo.dataDir, "databases")),
            ) to catalog.size
        }
        sizes = result.first
        modelCount = result.second
    }
    Text("Local storage", style = MaterialTheme.typography.titleMedium)
    sizes.forEach { (label, bytes) -> Text("$label · ${settingsSizeLabel(bytes)}") }
    Text("$modelCount supported model file(s) in the model catalog.")
    Button(onClick = onModels) { Text("Manage installed models") }
    Text("Knowledge, conversations, databases, and model files are preserved by Clear temporary cache. Settings backup covers selected preferences only; it is not a full app backup.")
    SettingsBackupControls()
    ConversationHistoryDataControls()
    OutlinedButton(enabled = !clearing, onClick = { confirm = true }) { Text(if (clearing) "Clearing…" else "Clear temporary cache") }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Clear temporary cache?") },
        text = { Text("Only files under the app cache directory will be removed. Saved app data and installed models are not included.") },
        confirmButton = {
            TextButton(onClick = {
                confirm = false
                clearing = true
                scope.launch {
                    withContext(Dispatchers.IO) {
                        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                    }
                    refresh++
                    clearing = false
                }
            }) { Text("Clear cache") }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

@Composable
internal fun DevicePerformanceSettings(onModels: () -> Unit) {
    val context = LocalContext.current
    var refreshed by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("Checking device resources…") }
    LaunchedEffect(context, refreshed) {
        status = withContext(Dispatchers.IO) { deviceResourceSummary(context) }
    }
    Text("Current device resources", style = MaterialTheme.typography.titleMedium)
    Text(status)
    Button(onClick = { refreshed++ }) { Text("Refresh device status") }
    Button(onClick = onModels) { Text("Review model storage and resources") }
    Text("Android may restrict background work or model loading based on device policy, heat, memory, or battery.")
}

@Composable
internal fun ProactiveNotificationSettings() {
    val context = LocalContext.current
    var settings by remember(context) { mutableStateOf(ProactivePreferences.load(context)) }
    var hourPicker by remember { mutableStateOf<String?>(null) }
    fun save(next: ProactiveSettings) {
        settings = next
        ProactivePreferences.save(context, next)
    }
    Text("Proactive notifications", style = MaterialTheme.typography.titleMedium)
    SettingSwitch("Allow proactive notifications", "Pausing notifications does not disable Today or saved reminders.", settings.notificationsEnabled) {
        save(settings.copy(notificationsEnabled = it))
    }
    SettingSwitch("Quiet hours", "Suppress proactive notifications during this daily window.", settings.quietHoursEnabled) {
        save(settings.copy(quietHoursEnabled = it))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = { hourPicker = "start" }) { Text("Start: ${hourLabel(settings.quietStartHour)}") }
        OutlinedButton(onClick = { hourPicker = "end" }) { Text("End: ${hourLabel(settings.quietEndHour)}") }
    }
    Text("Maximum notifications per day: ${settings.maxNotificationsPerDay}")
    Slider(
        value = settings.maxNotificationsPerDay.toFloat(),
        onValueChange = { save(settings.copy(maxNotificationsPerDay = it.toInt().coerceIn(1, 10))) },
        valueRange = 1f..10f,
        steps = 8,
    )
    Text("Sent today: ${if (settings.sentTodayDateIso.isBlank()) 0 else settings.sentTodayCount}. Daily limit resets on the next local date.")
    if (hourPicker != null) {
        val field = hourPicker!!
        val current = if (field == "start") settings.quietStartHour else settings.quietEndHour
        AlertDialog(
            onDismissRequest = { hourPicker = null },
            title = { Text(if (field == "start") "Quiet hours start" else "Quiet hours end") },
            text = {
                Column {
                    Text("Selected: ${hourLabel(current)}")
                    Slider(
                        value = current.toFloat(),
                        onValueChange = {
                            val hour = it.toInt().coerceIn(0, 23)
                            save(if (field == "start") settings.copy(quietStartHour = hour) else settings.copy(quietEndHour = hour))
                        },
                        valueRange = 0f..23f,
                        steps = 22,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { hourPicker = null }) { Text("Done") } },
        )
    }
    Text("Android notification channels and OS permission are controlled in Android settings.")
    Button(onClick = {
        val intent = if (Build.VERSION.SDK_INT >= 26) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        }
        openSettingsIntent(context, intent)
    }) { Text("Open Android notification settings") }
}

@Composable
internal fun AboutInformationSettings() {
    val context = LocalContext.current
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "Unavailable"
    }
    Text("Zalmoxis", style = MaterialTheme.typography.titleLarge)
    Text("Version $version")
    AppUpdateSettings()
    LegalNoticesSettings()
    OutlinedButton(onClick = { openSettingsIntent(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/andreipath26/zalmoxis"))) }) {
        Text("Project repository")
    }
    OutlinedButton(onClick = { openSettingsIntent(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/andreipath26/zalmoxis/issues"))) }) {
        Text("Report an issue")
    }
    OutlinedButton(onClick = { openSettingsIntent(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/andreipath26/zalmoxis/blob/main/THREAT-MODEL.md"))) }) {
        Text("Security and threat model")
    }
    Text("Review model-specific terms before use. App licensing and third-party notices do not grant rights to separately licensed models or services.")
}

@Composable
private fun SettingSwitch(label: String, description: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}

private fun settingsDirectoryBytes(root: File): Long =
    runCatching { root.walkTopDown().filter { it.isFile }.sumOf { it.length() } }.getOrDefault(0L)

private fun hourLabel(hour: Int): String = "%02d:00".format(Locale.ROOT, hour.coerceIn(0, 23))

private fun openSettingsIntent(context: Context, intent: Intent) {
    runCatching {
        if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}

private fun deviceResourceSummary(context: Context): String {
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memory = ActivityManager.MemoryInfo()
    activityManager.getMemoryInfo(memory)
    val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    val battery = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val thermal = if (Build.VERSION.SDK_INT >= 29) runCatching {
        when (powerManager.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "normal"
            PowerManager.THERMAL_STATUS_LIGHT -> "light"
            PowerManager.THERMAL_STATUS_MODERATE -> "moderate"
            PowerManager.THERMAL_STATUS_SEVERE -> "severe"
            PowerManager.THERMAL_STATUS_CRITICAL -> "critical"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "emergency"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "shutdown"
            else -> "unknown"
        }
    }.getOrDefault("unknown") else "not reported by Android"
    return buildString {
        append("Available RAM: ${settingsSizeLabel(memory.availMem)} of ${settingsSizeLabel(memory.totalMem)}")
        append(if (memory.lowMemory) " · Android reports low memory" else "")
        append("\nBattery: ${if (battery in 0..100) "$battery%" else "unavailable"}")
        append(" · power saving ${if (powerManager.isPowerSaveMode) "on" else "off"}")
        append("\nThermal status: $thermal")
    }
}
