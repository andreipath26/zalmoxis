package com.zalmoxis.app

import android.app.ActivityManager
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager

enum class DeviceRamTier(val label: String) {
    BELOW_6GB("Under 6 GB RAM"),
    RAM_6_TO_7GB("6–7 GB RAM"),
    RAM_8GB_PLUS("8+ GB RAM"),
}

enum class ThermalTier(val label: String) {
    NOMINAL("Nominal"),
    WARM("Warm"),
    THROTTLED("Throttled"),
    CRITICAL("Critical"),
}

data class DeviceSnapshot(
    val totalRamGb: Double,
    val availableRamMb: Long,
    val lowMemory: Boolean,
    val batteryPercent: Int?,
    val isCharging: Boolean,
    val powerSaveMode: Boolean,
    val thermalTier: ThermalTier,
    val lowMemoryThresholdMb: Long = 0L,
)

data class InferenceBudget(
    val ramTier: DeviceRamTier,
    val allowHeavyInference: Boolean,
    val recommendedMaxTokens: Int,
    val recommendedCatalogEntryId: String?,
    val warningReason: String?,
)

data class InferenceBenchmarkRecord(
    val modelName: String,
    val firstTokenMs: Long?,
    val totalMs: Long,
    val outputChars: Int,
    val thermalTier: ThermalTier,
    val recordedAtEpochMs: Long,
)

object DeviceQualificationPolicy {
    fun classifyRam(totalRamGb: Double): DeviceRamTier = when {
        totalRamGb >= 7.5 -> DeviceRamTier.RAM_8GB_PLUS
        totalRamGb >= 5.5 -> DeviceRamTier.RAM_6_TO_7GB
        else -> DeviceRamTier.BELOW_6GB
    }

    fun evaluateBudget(
        snapshot: DeviceSnapshot,
        catalogEntries: List<ModelCatalogEntry> = ModelCatalog.entries,
    ): InferenceBudget {
        val ramTier = classifyRam(snapshot.totalRamGb)
        // Gallery presents allowlisted models in catalog order. Keep that order for
        // the default recommendation so a larger model is not selected just because it fits.
        val recommended = catalogEntries
            .firstOrNull { snapshot.totalRamGb + 0.5 >= it.minimumMemoryGb }

        if (snapshot.thermalTier == ThermalTier.CRITICAL) {
            return InferenceBudget(
                ramTier = ramTier,
                allowHeavyInference = false,
                recommendedMaxTokens = 0,
                recommendedCatalogEntryId = recommended?.id,
                warningReason = "Device thermal state is critical. Local LLM inference is paused; offline Instant Skills, Today, and Memory remain active.",
            )
        }

        if (snapshot.lowMemory || snapshot.availableRamMb in 1..650) {
            return InferenceBudget(
                ramTier = ramTier,
                allowHeavyInference = false,
                recommendedMaxTokens = 128,
                recommendedCatalogEntryId = recommended?.id,
                warningReason = "Available RAM is low (${snapshot.availableRamMb} MB). Close background apps or use Instant Skills and Today.",
            )
        }

        if (snapshot.batteryPercent != null && snapshot.batteryPercent <= 10 && !snapshot.isCharging) {
            return InferenceBudget(
                ramTier = ramTier,
                allowHeavyInference = false,
                recommendedMaxTokens = 128,
                recommendedCatalogEntryId = recommended?.id,
                warningReason = "Battery is at ${snapshot.batteryPercent}% and not charging. Heavy LLM inference is paused to preserve battery.",
            )
        }

        val maxTokens = when {
            snapshot.thermalTier == ThermalTier.THROTTLED || snapshot.powerSaveMode -> 256
            snapshot.thermalTier == ThermalTier.WARM -> 512
            ramTier == DeviceRamTier.RAM_8GB_PLUS -> 1024
            else -> 512
        }

        val warning = when {
            ramTier == DeviceRamTier.BELOW_6GB ->
                "Detected ~${"%.1f".format(snapshot.totalRamGb)} GB RAM. Catalog models require at least 6 GB RAM; Instant Skills, Memory, and Today work offline without a model."
            snapshot.thermalTier == ThermalTier.THROTTLED ->
                "Device is thermally throttled; output length capped to $maxTokens tokens."
            snapshot.powerSaveMode ->
                "Battery Saver is active; output length capped to $maxTokens tokens."
            else -> null
        }

        return InferenceBudget(
            ramTier = ramTier,
            allowHeavyInference = ramTier != DeviceRamTier.BELOW_6GB,
            recommendedMaxTokens = maxTokens,
            recommendedCatalogEntryId = recommended?.id,
            warningReason = warning,
        )
    }

    fun isModelCompatible(entry: ModelCatalogEntry, snapshot: DeviceSnapshot): Boolean =
        snapshot.totalRamGb + 0.5 >= entry.minimumMemoryGb
}

object DeviceQualificationInspector {
    fun capture(context: Context): DeviceSnapshot {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        val totalRamGb = memInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val availableRamMb = memInfo.availMem / (1024L * 1024L)

        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val batteryPct = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.takeIf { it in 0..100 }
        val isCharging = batteryManager?.isCharging ?: false

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val powerSave = powerManager?.isPowerSaveMode ?: false
        val thermalTier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
            when (powerManager.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE,
                PowerManager.THERMAL_STATUS_LIGHT -> ThermalTier.NOMINAL
                PowerManager.THERMAL_STATUS_MODERATE -> ThermalTier.WARM
                PowerManager.THERMAL_STATUS_SEVERE -> ThermalTier.THROTTLED
                PowerManager.THERMAL_STATUS_CRITICAL,
                PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN -> ThermalTier.CRITICAL
                else -> ThermalTier.NOMINAL
            }
        } else {
            ThermalTier.NOMINAL
        }

        return DeviceSnapshot(
            totalRamGb = totalRamGb,
            availableRamMb = availableRamMb,
            lowMemory = memInfo.lowMemory,
            batteryPercent = batteryPct,
            isCharging = isCharging,
            powerSaveMode = powerSave,
            thermalTier = thermalTier,
            lowMemoryThresholdMb = memInfo.threshold / (1024L * 1024L),
        )
    }
}
