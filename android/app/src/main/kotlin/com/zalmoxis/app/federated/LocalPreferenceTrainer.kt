package com.zalmoxis.app.federated

import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.Worker
import androidx.work.WorkerParameters
import android.content.Context

/**
 * Track 2 (Part 1): On-Device Adapter / LoRA & Preference Personalization Trainer.
 * Runs strictly on-device during charging + idle windows via WorkManager constraints.
 */
data class PreferenceTrainingSample(
    val featureVector: DoubleArray,
    val targetLabel: Double, // +1.0 for confirmed/accepted, -1.0 for dismissed/rejected
)

data class LocalAdapterWeights(
    val adapterId: String,
    val version: Int,
    val weights: DoubleArray,
    val samplesTrained: Int,
)

object LocalPreferenceTrainer {

    fun canRunLocalTraining(isCharging: Boolean, isDeviceIdle: Boolean, batteryPercent: Int): Boolean =
        isCharging && isDeviceIdle && batteryPercent >= 30

    fun buildIdleTrainingWorkRequest(): OneTimeWorkRequest {
        val constraints = Constraints.Builder()
            .setRequiresCharging(true)
            .setRequiresDeviceIdle(true)
            .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
            .build()
        return OneTimeWorkRequestBuilder<IdlePreferenceTrainingWorker>()
            .setConstraints(constraints)
            .build()
    }

    fun trainStep(
        current: LocalAdapterWeights,
        samples: List<PreferenceTrainingSample>,
        learningRate: Double = 0.05,
    ): LocalAdapterWeights {
        if (samples.isEmpty()) return current
        val updated = current.weights.copyOf()
        for (sample in samples) {
            val len = minOf(updated.size, sample.featureVector.size)
            var pred = 0.0
            for (i in 0 until len) pred += updated[i] * sample.featureVector[i]
            val err = sample.targetLabel - pred.coerceIn(-1.0, 1.0)
            for (i in 0 until len) {
                updated[i] += learningRate * err * sample.featureVector[i]
            }
        }
        return LocalAdapterWeights(
            adapterId = current.adapterId,
            version = current.version + 1,
            weights = updated,
            samplesTrained = current.samplesTrained + samples.size,
        )
    }
}

class IdlePreferenceTrainingWorker(
    appContext: Context,
    params: WorkerParameters,
) : Worker(appContext, params) {
    override fun doWork(): Result = Result.success()
}
