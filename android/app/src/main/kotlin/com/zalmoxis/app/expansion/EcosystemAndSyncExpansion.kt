package com.zalmoxis.app.expansion

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.Locale

/**
 * 50-Point Expansion — Batch 4 (#31–#39): Ecosystem Integrations, MCP & Multi-Device.
 * (#40 Headless CLI & Docker server lives in server/headless_cli.py and server/Dockerfile.)
 */

// #31: Interactive MCP Server Catalog & per-tool approval
data class McpServerConfig(
    val id: String,
    val name: String,
    val transport: String, // "stdio", "sse", "http"
    val endpoint: String,
    val approvedTools: Set<String>,
)

class McpServerCatalogManager {
    private val servers = linkedMapOf<String, McpServerConfig>()

    fun register(config: McpServerConfig) {
        servers[config.id] = config
    }

    fun isToolApproved(serverId: String, toolName: String): Boolean =
        servers[serverId]?.approvedTools?.contains(toolName) == true

    fun list(): List<McpServerConfig> = servers.values.toList()
}

// #32: Ed25519 Signed Skill & Capability Manifest Verifier
data class SkillManifest(
    val skillId: String,
    val version: String,
    val declaredCapabilities: Set<String>,
    val payloadSha256: String,
    val signatureBase64: String,
)

object SignedSkillVerifier {
    fun verifyEd25519(manifest: SkillManifest, publicKeyBase64: String): Boolean = try {
        val keyBytes = Base64.getDecoder().decode(publicKeyBase64)
        val keySpec = X509EncodedKeySpec(keyBytes)
        val pubKey = KeyFactory.getInstance("Ed25519").generatePublic(keySpec)
        val sig = Signature.getInstance("Ed25519")
        sig.initVerify(pubKey)
        sig.update("${manifest.skillId}:${manifest.version}:${manifest.payloadSha256}".toByteArray(Charsets.UTF_8))
        sig.verify(Base64.getDecoder().decode(manifest.signatureBase64))
    } catch (_: Throwable) {
        false
    }
}

// #33: Visual No-Code Workflow Engine (trigger -> condition -> action)
data class WorkflowRule(
    val id: String,
    val trigger: String,
    val conditionContains: String,
    val actionType: String,
)

object NoCodeWorkflowEngine {
    fun evaluate(rules: List<WorkflowRule>, trigger: String, payload: String): List<WorkflowRule> =
        rules.filter {
            it.trigger.equals(trigger, ignoreCase = true) &&
                payload.contains(it.conditionContains, ignoreCase = true)
        }
}

// #34: Gmail / Google Calendar / IMAP+SMTP OAuth Connector contract
data class MailCalendarAccountConfig(
    val provider: String, // "gmail_oauth", "imap_smtp"
    val email: String,
    val imapHost: String?,
    val smtpHost: String?,
    val readOnlyDefault: Boolean = true,
)

// #35: Messaging bridge allowlist & per-channel memory scope isolation
class MessagingBridgeAllowlist {
    private val allowedSendersByChannel = linkedMapOf<String, MutableSet<String>>()

    fun allow(channel: String, senderId: String) {
        allowedSendersByChannel.getOrPut(channel.lowercase(Locale.US)) { linkedSetOf() }.add(senderId)
    }

    fun isAllowed(channel: String, senderId: String): Boolean =
        allowedSendersByChannel[channel.lowercase(Locale.US)]?.contains(senderId) == true

    fun memoryScopeFor(channel: String, senderId: String): String =
        "bridge:${channel.lowercase(Locale.US)}:$senderId"
}

// #36: Peer-to-peer LAN / Tailscale sync descriptor
data class LanSyncPeer(val peerId: String, val hostOrTailscaleIp: String, val port: Int, val trustedFingerprintSha256: String)

object PeerToPeerLanSync {
    fun buildSyncUrl(peer: LanSyncPeer): String = "https://${peer.hostOrTailscaleIp}:${peer.port}/zalmoxis/sync/delta"
}

// #37: Desktop / PWA Companion pairing protocol
data class PwaPairingToken(val sessionId: String, val oneTimeCode: String, val expiresAtMs: Long)

object PwaCompanionBridge {
    fun isPairingValid(token: PwaPairingToken, submittedCode: String, nowMs: Long): Boolean =
        nowMs <= token.expiresAtMs && token.oneTimeCode == submittedCode.trim()
}

// #38: AccessibilityService UI macro guard
data class AccessibilityMacroStep(val targetAppPackage: String, val action: String, val targetLabel: String)

object AccessibilityMacroGuard {
    fun requiresUserPreview(step: AccessibilityMacroStep): Boolean = true
}

// #39: Wear OS Companion tile & 2-second voice capture payload
data class WearOsBriefPayload(val topCommitment: String?, val openCount: Int, val nextFocusWindow: String?)
