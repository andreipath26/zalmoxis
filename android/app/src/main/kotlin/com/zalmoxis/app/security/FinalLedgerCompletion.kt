package com.zalmoxis.app.security

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Final Ledger Completion Modules:
 * 1. TufUpdateMetadataVerifier (foundation.012 / foundation.013): anti-rollback, expiry & Ed25519 signature check.
 * 2. CapabilityStateMachine (foundation.007): deterministic runtime capability state transitions.
 * 3. McpL4TunnelPolicy (addendum-dual-mcp.004): pinned-fingerprint secure remote tunnel policy.
 */

data class TufUpdateManifest(
    val versionCode: Int,
    val expiresAtMs: Long,
    val apkSha256: String,
    val signatureBase64: String,
)

object TufUpdateMetadataVerifier {
    fun verify(
        manifest: TufUpdateManifest,
        installedVersionCode: Int,
        nowMs: Long,
        trustedPublicKeyBase64: String,
    ): Pair<Boolean, String> {
        if (manifest.versionCode <= installedVersionCode) {
            return false to "Rollback blocked: ${manifest.versionCode} <= $installedVersionCode"
        }
        if (nowMs > manifest.expiresAtMs) {
            return false to "Update manifest expired"
        }
        val sigOk = try {
            val pubBytes = Base64.getDecoder().decode(trustedPublicKeyBase64)
            val pubKey = KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(pubBytes))
            val sig = Signature.getInstance("Ed25519")
            sig.initVerify(pubKey)
            sig.update("${manifest.versionCode}:${manifest.expiresAtMs}:${manifest.apkSha256}".toByteArray(Charsets.UTF_8))
            sig.verify(Base64.getDecoder().decode(manifest.signatureBase64))
        } catch (_: Throwable) {
            false
        }
        return if (sigOk) true to "Verified TUF manifest v${manifest.versionCode}" else false to "Invalid TUF Ed25519 signature"
    }
}

enum class RuntimeCapabilityState { OFFLINE_ONLY, LOCAL_READY, HYBRID_BRIDGED, THERMAL_THROTTLED, EMERGENCY_STOPPED }

object CapabilityStateMachine {
    fun resolve(
        emergencyStop: Boolean,
        thermalSevere: Boolean,
        localModelLoaded: Boolean,
        hostedBridgeActive: Boolean,
        localOnlyEnforced: Boolean,
    ): RuntimeCapabilityState = when {
        emergencyStop -> RuntimeCapabilityState.EMERGENCY_STOPPED
        thermalSevere -> RuntimeCapabilityState.THERMAL_THROTTLED
        localOnlyEnforced -> RuntimeCapabilityState.OFFLINE_ONLY
        localModelLoaded && hostedBridgeActive -> RuntimeCapabilityState.HYBRID_BRIDGED
        localModelLoaded -> RuntimeCapabilityState.LOCAL_READY
        else -> RuntimeCapabilityState.OFFLINE_ONLY
    }
}

data class McpL4TunnelEndpoint(
    val transport: String, // "tailscale" | "wireguard" | "mtls"
    val host: String,
    val port: Int,
    val pinnedCertSha256: String,
)

object McpL4TunnelPolicy {
    fun validate(endpoint: McpL4TunnelEndpoint): Pair<Boolean, String> {
        val allowedTransport = endpoint.transport in setOf("tailscale", "wireguard", "mtls")
        if (!allowedTransport) return false to "Unsupported tunnel transport: ${endpoint.transport}"
        if (endpoint.pinnedCertSha256.length != 64) return false to "Pinned SHA-256 certificate fingerprint required"
        if (endpoint.port !in 1..65535 || endpoint.host.isBlank()) return false to "Invalid tunnel host or port"
        return true to "Valid MCP-L4 ${endpoint.transport} tunnel"
    }
}
