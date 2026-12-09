package com.zalmoxis.app.bridge

/**
 * Multi-Provider Routing Engine (Addendum Multi-Provider)
 *
 * Directs inference requests based on privacy tier, connectivity, and model capability:
 * - Tier 0: ON_DEVICE_LITERT (Private, 0-network, zero telemetry)
 * - Tier 1: LOCAL_KILN_DESKTOP (NectarLink E2EE local sync to desktop GPU)
 * - Tier 2: HOSTED_MCP_BRIDGE (Hosted MCP relay for DeepSeek, Claude, ChatGPT - zero keys on phone)
 */

enum class ProviderTier(val tierRank: Int) {
    ON_DEVICE(0),
    LOCAL_DESKTOP_KILN(1),
    HOSTED_MCP_BRIDGE(2)
}

data class ProviderEndpoint(
    val id: String,
    val displayName: String,
    val tier: ProviderTier,
    val isAvailable: Boolean,
    val supportsImages: Boolean,
    val privacyLevel: String, // "AIR_GAPPED", "LOCAL_ENCRYPTED", "HOSTED_ISOLATED"
)

data class RouteResolution(
    val selectedEndpoint: ProviderEndpoint,
    val fallbackReason: String? = null,
) {
    val canExecute: Boolean get() = selectedEndpoint.isAvailable
}

object ProviderRouter {

    fun resolveRoute(
        requestedProviderId: String?,
        isNetworkAvailable: Boolean,
        requiresImage: Boolean,
        isSensitiveMemoryQuery: Boolean,
        configuredEndpoints: List<ProviderEndpoint>,
    ): RouteResolution {
        val defaultLocal = configuredEndpoints.firstOrNull {
            it.tier == ProviderTier.ON_DEVICE && it.isAvailable && (!requiresImage || it.supportsImages)
        }
            ?: ProviderEndpoint(
                id = "litert-local",
                displayName = "No compatible on-device model available",
                tier = ProviderTier.ON_DEVICE,
                isAvailable = false,
                supportsImages = false,
                privacyLevel = "AIR_GAPPED"
            )

        // Rule 1: Sensitive personal memory queries MUST stay on-device
        if (isSensitiveMemoryQuery) {
            return RouteResolution(
                selectedEndpoint = defaultLocal,
                fallbackReason = "Enforced on-device routing: query contains sensitive personal facts."
            )
        }

        // Rule 2: Offline status -> force Tier 0
        if (!isNetworkAvailable) {
            return RouteResolution(
                selectedEndpoint = defaultLocal,
                fallbackReason = "Offline: Falling back to local on-device inference."
            )
        }

        // Rule 3: Match user requested endpoint if available
        if (requestedProviderId != null) {
            val candidate = configuredEndpoints.firstOrNull { it.id == requestedProviderId && it.isAvailable }
            if (candidate != null) {
                if (requiresImage && !candidate.supportsImages) {
                    return RouteResolution(
                        selectedEndpoint = defaultLocal,
                        fallbackReason = "Requested provider does not support images. Routing to on-device multimodal runtime."
                    )
                }
                return RouteResolution(selectedEndpoint = candidate)
            }
        }

        // Rule 4: Prefer Local Desktop KILN if available, else ON_DEVICE
        val kiln = configuredEndpoints.firstOrNull { it.tier == ProviderTier.LOCAL_DESKTOP_KILN && it.isAvailable }
        if (kiln != null && (!requiresImage || kiln.supportsImages)) {
            return RouteResolution(selectedEndpoint = kiln)
        }

        return RouteResolution(selectedEndpoint = defaultLocal,
            fallbackReason = if (!defaultLocal.isAvailable) "No compatible local provider available; configure or download a model." else null)
    }
}
