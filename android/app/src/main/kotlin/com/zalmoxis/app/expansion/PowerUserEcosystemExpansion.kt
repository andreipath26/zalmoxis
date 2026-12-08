package com.zalmoxis.app.expansion

/**
 * 60-Point Mega Expansion — Section 5 (#47–#54): Developer, Power-User & Self-Hosted Ecosystem.
 */

// #47: Ollama / LM Studio / vLLM LAN Bridge config
data class LanInferenceEndpoint(val provider: String, val hostOrTailscaleIp: String, val port: Int, val modelName: String) {
    val baseUrl: String get() = "http://$hostOrTailscaleIp:$port/v1"
}

// #48: KDE Connect / Raycast / Alfred Handoff payload
data class DesktopHandoffPayload(val kind: String, val content: String, val deviceName: String)

// #49: Tasker / MacroDroid Intent Plugin action constants
object AutomationIntentActions {
    const val ACTION_BRAIN_DUMP = "com.zalmoxis.app.action.BRAIN_DUMP"
    const val ACTION_QUERY_TODAY = "com.zalmoxis.app.action.QUERY_TODAY"
    const val ACTION_START_FOCUS = "com.zalmoxis.app.action.START_FOCUS"
}

// #50: In-App SQLite / FTS5 Read-Only Query Console (delegates to SafeReadOnlySqlGuard)
object InAppSqlConsole {
    fun validateQuery(sql: String): Boolean = SafeReadOnlySqlGuard.isSafeSelectOnly(sql)
}

// #51: Parameterized Prompt Template Library
data class PromptTemplate(val command: String, val templateText: String)

object PromptTemplateLibrary {
    fun render(template: PromptTemplate, variables: Map<String, String>): String {
        var out = template.templateText
        variables.forEach { (k, v) -> out = out.replace("{{$k}}", v) }
        return out
    }
}

// #52: Automated Nightly Git Backup config for Markdown vault
data class GitVaultBackupConfig(val remoteSshUrl: String, val branch: String = "main", val nightlyEnabled: Boolean = true)

// #53: Multi-Vault Profiles with separate encryption keys
data class VaultProfile(val id: String, val displayName: String, val dbFileName: String, val keyAlias: String)

// #54: SSH / SFTP Remote Vault Mount config
data class SftpMountConfig(val host: String, val port: Int = 22, val username: String, val remotePath: String, val keyFingerprint: String)
