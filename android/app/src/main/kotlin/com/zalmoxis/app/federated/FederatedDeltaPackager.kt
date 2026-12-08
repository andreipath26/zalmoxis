package com.zalmoxis.app.federated

import com.zalmoxis.app.bridge.EncryptedEnvelope
import com.zalmoxis.app.bridge.NectarLinkCryptoPolicy
import com.zalmoxis.app.security.EgressGuardPolicy
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.SecureRandom
import kotlin.math.ln
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * Track 2 (Part 2): Differential Privacy & Encrypted Gradient/Delta Packager.
 *
 * Raw memory records, embeddings, and personal documents never leave the device.
 * Only L2-clipped, DP-noised weight deltas are packaged into NectarLink E2EE envelopes
 * when the user explicitly opts in and EgressGuardPolicy approves the endpoint.
 */
data class DifferentialPrivacyConfig(
    val federatedOptIn: Boolean = false,
    val maxL2Norm: Double = 1.0,
    val noiseScale: Double = 0.05,
    val epsilonBudget: Double = 2.0,
)

data class PackagedFederatedUpdate(
    val adapterId: String,
    val baseVersion: Int,
    val clippedL2Norm: Double,
    val epsilonBudget: Double,
    val encryptedEnvelope: EncryptedEnvelope,
    val validatedEndpointUrl: String,
)

object FederatedDeltaPackager {

    fun clipByL2Norm(delta: DoubleArray, maxL2Norm: Double): DoubleArray {
        require(maxL2Norm > 0.0) { "maxL2Norm must be positive." }
        var sumSq = 0.0
        for (v in delta) sumSq += v * v
        val norm = sqrt(sumSq)
        if (norm <= maxL2Norm || norm == 0.0) return delta.copyOf()
        val scale = maxL2Norm / norm
        return DoubleArray(delta.size) { i -> delta[i] * scale }
    }

    fun addLaplacianNoise(
        clippedDelta: DoubleArray,
        noiseScale: Double,
        random: SecureRandom = SecureRandom(),
    ): DoubleArray {
        if (noiseScale <= 0.0) return clippedDelta.copyOf()
        return DoubleArray(clippedDelta.size) { i ->
            // Inverse CDF of Laplace(0, b): -b * sgn(u) * ln(1 - 2|u|) where u in (-0.5, 0.5)
            val u = (random.nextDouble() - 0.5).coerceIn(-0.499999, 0.499999)
            val laplace = -noiseScale * sign(u) * ln(1.0 - 2.0 * kotlin.math.abs(u))
            clippedDelta[i] + laplace
        }
    }

    fun l2Norm(vec: DoubleArray): Double {
        var sumSq = 0.0
        for (v in vec) sumSq += v * v
        return sqrt(sumSq)
    }

    fun packageUpdate(
        config: DifferentialPrivacyConfig,
        adapterId: String,
        baseVersion: Int,
        rawDelta: DoubleArray,
        aggregatorEndpointUrl: String,
        pairingSecret: String,
        random: SecureRandom = SecureRandom(),
    ): PackagedFederatedUpdate {
        require(config.federatedOptIn) { "Fail-closed: federated learning export requires explicit user opt-in." }
        val (validUrl, urlReason) = EgressGuardPolicy.validateOutboundUrl(aggregatorEndpointUrl)
        require(validUrl) { urlReason }

        val clipped = clipByL2Norm(rawDelta, config.maxL2Norm)
        val noised = addLaplacianNoise(clipped, config.noiseScale, random)
        val payloadJson = buildJsonObject {
            put("adapter_id", adapterId)
            put("base_version", baseVersion)
            put("epsilon", config.epsilonBudget)
            put("delta", buildJsonArray {
                noised.forEach { v -> add(kotlinx.serialization.json.JsonPrimitive(v)) }
            })
        }.toString()

        val key = NectarLinkCryptoPolicy.deriveSharedKey(pairingSecret)
        val envelope = NectarLinkCryptoPolicy.encrypt(payloadJson, key)
        return PackagedFederatedUpdate(
            adapterId = adapterId,
            baseVersion = baseVersion,
            clippedL2Norm = l2Norm(clipped),
            epsilonBudget = config.epsilonBudget,
            encryptedEnvelope = envelope,
            validatedEndpointUrl = aggregatorEndpointUrl.trim(),
        )
    }
}
