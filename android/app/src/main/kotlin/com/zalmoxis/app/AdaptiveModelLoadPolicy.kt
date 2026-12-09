package com.zalmoxis.app

/** Admission is not a prediction of resident memory. File-backed weights and delegate
 * buffers have different lifetimes. Never override Android's low-memory signal. */
internal object AdaptiveModelLoadPolicy {
    private const val MIB = 1024L * 1024L
    data class Plan(val backends: List<String>, val contextTokens: Int, val reducedMemory: Boolean)

    fun plan(snapshot: DeviceSnapshot, modelBytes: Long, catalogMinimumGb: Int?, gpuEligible: Boolean): Plan {
        require(modelBytes > 0) { "Model file is empty." }
        check(snapshot.totalRamGb.isFinite() && snapshot.totalRamGb > 0 && snapshot.availableRamMb > 0) {
            "Cannot measure device memory. Retry model loading."
        }
        val budget = DeviceQualificationPolicy.evaluateBudget(snapshot)
        check(budget.allowHeavyInference) { budget.warningReason ?: "Local inference resource budget paused." }
        if (catalogMinimumGb != null) {
            check(snapshot.totalRamGb + 0.5 >= catalogMinimumGb) {
                "This model requires a device with at least ${catalogMinimumGb} GB RAM."
            }
        }
        val modelMb = (modelBytes - 1) / MIB + 1
        val totalMb = (snapshot.totalRamGb * 1024).toLong()
        check(modelMb <= totalMb / 2) { "Model is too large for this device's total RAM. Choose a smaller model." }
        val floor = maxOf(768L, snapshot.lowMemoryThresholdMb)
        check(snapshot.availableRamMb > floor) {
            "Android memory pressure is too high (${snapshot.availableRamMb} MB available; safety floor $floor MB). Close unused apps or choose a smaller model."
        }
        val reduced = snapshot.availableRamMb < modelMb + 768L ||
            snapshot.thermalTier != ThermalTier.NOMINAL || snapshot.powerSaveMode
        return Plan(
            backends = if (gpuEligible && !reduced) listOf("GPU", "CPU") else listOf("CPU"),
            contextTokens = if (reduced) 1024 else 2048,
            reducedMemory = reduced,
        )
    }
}
