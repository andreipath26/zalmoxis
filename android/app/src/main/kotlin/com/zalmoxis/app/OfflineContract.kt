package com.zalmoxis.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

enum class OfflineCapabilityStatus(val label: String) {
    AVAILABLE_OFFLINE("Available offline"),
    REQUIRES_MODEL("Requires local model"),
    REQUIRES_NETWORK("Requires network"),
    UNAVAILABLE("Unavailable"),
}

data class OfflineCapabilityItem(
    val id: String,
    val name: String,
    val status: OfflineCapabilityStatus,
    val detail: String,
)

data class OfflineContractReport(
    val networkConnected: Boolean,
    val telemetrySent: Boolean = false,
    val crashReportsContainSensitiveData: Boolean = false,
    val capabilities: List<OfflineCapabilityItem>,
)

object OfflineContractEvaluator {
    fun evaluate(
        networkConnected: Boolean,
        modelLoaded: Boolean,
        loadedModelName: String?,
        speechRecognitionAvailable: Boolean,
        offlineTtsReady: Boolean,
    ): OfflineContractReport {
        val items = listOf(
            OfflineCapabilityItem(
                id = "memory-vector",
                name = "Memory, 64-dim vector search & deletion certificates",
                status = OfflineCapabilityStatus.AVAILABLE_OFFLINE,
                detail = "Runs 100% locally in SQLite v4 without network or loaded LLM.",
            ),
            OfflineCapabilityItem(
                id = "today-commitments",
                name = "Commitment capture, Today brief & scheduled Sentinel Watch",
                status = OfflineCapabilityStatus.AVAILABLE_OFFLINE,
                detail = "Deterministic parser, SQLite persistence, and WorkManager checks work offline.",
            ),
            OfflineCapabilityItem(
                id = "tier1-tier2",
                name = "Tier 1 Instant Skills & Tier 2 Deterministic Workflows",
                status = OfflineCapabilityStatus.AVAILABLE_OFFLINE,
                detail = "Math, unit conversions, date math, and audited workflows run in <100ms with 0 tokens.",
            ),
            OfflineCapabilityItem(
                id = "audit-export",
                name = "Hash-linked audit log & JSON memory export/import",
                status = OfflineCapabilityStatus.AVAILABLE_OFFLINE,
                detail = "Inspect, verify, export, or hard-delete local records offline at any time.",
            ),
            OfflineCapabilityItem(
                id = "local-llm",
                name = "Local LLM chat & multimodal vision",
                status = if (modelLoaded) OfflineCapabilityStatus.AVAILABLE_OFFLINE else OfflineCapabilityStatus.REQUIRES_MODEL,
                detail = if (modelLoaded) {
                    "Loaded: ${loadedModelName ?: "local .litertlm"} (runs completely offline)."
                } else {
                    "Import or download a .litertlm model in Models; inference runs offline once loaded."
                },
            ),
            OfflineCapabilityItem(
                id = "voice-tts",
                name = "Offline speech synthesis (Kokoro / Android TTS)",
                status = if (offlineTtsReady) OfflineCapabilityStatus.AVAILABLE_OFFLINE else OfflineCapabilityStatus.UNAVAILABLE,
                detail = if (offlineTtsReady) {
                    "Ready for local readout without network."
                } else {
                    "Initializing or waiting for local TTS engine."
                },
            ),
            OfflineCapabilityItem(
                id = "voice-asr",
                name = "On-device speech recognition",
                status = if (speechRecognitionAvailable) OfflineCapabilityStatus.AVAILABLE_OFFLINE else OfflineCapabilityStatus.UNAVAILABLE,
                detail = "Uses Android on-device recognizer when an offline language pack is installed.",
            ),
            OfflineCapabilityItem(
                id = "network-research",
                name = "GitHub Research & Agent Bridge handoff",
                status = if (networkConnected) OfflineCapabilityStatus.REQUIRES_NETWORK else OfflineCapabilityStatus.REQUIRES_NETWORK,
                detail = if (networkConnected) {
                    "Network detected; stops cleanly when offline."
                } else {
                    "Offline right now — network features are paused."
                },
            ),
        )
        return OfflineContractReport(
            networkConnected = networkConnected,
            telemetrySent = false,
            crashReportsContainSensitiveData = false,
            capabilities = items,
        )
    }
}

object OfflineContractInspector {
    fun isNetworkConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
