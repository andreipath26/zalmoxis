package com.zalmoxis.app

import android.content.Context
import com.zalmoxis.app.security.OwaspMasvsAudit
import org.json.JSONObject
import java.io.File

/**
 * Phase 7: Local-only Beta Diagnostic & Readiness Exporter.
 * Contains zero PII, zero memory content, and zero network telemetry.
 */
object BetaFeedbackExporter {
    fun buildDiagnosticJson(
        context: Context,
        loadedModelName: String?,
        lastInference: InferenceBenchmarkRecord?,
        openCommitmentsCount: Int,
        auditHeadHash: String,
    ): String {
        val snapshot = DeviceQualificationInspector.capture(context)
        val masvs = OwaspMasvsAudit.runChecklist(context)
        val root = JSONObject()
            .put("schema", "zalmoxis.beta.diagnostic.v1")
            .put("generated_at_ms", System.currentTimeMillis())
            .put("telemetry_sent", false)
            .put("total_ram_gb", String.format(java.util.Locale.US, "%.2f", snapshot.totalRamGb))
            .put("available_ram_mb", snapshot.availableRamMb)
            .put("thermal_tier", snapshot.thermalTier.name)
            .put("loaded_model", loadedModelName ?: "none")
            .put("open_commitments_count", openCommitmentsCount)
            .put("audit_head_sha256", auditHeadHash)
            .put("masvs_passed", masvs.count { it.passed })
            .put("masvs_total", masvs.size)
        if (lastInference != null) {
            root.put("last_inference_ms", lastInference.totalMs)
                .put("last_first_token_ms", lastInference.firstTokenMs ?: -1L)
        }
        return root.toString(2)
    }

    fun writeLocalReport(context: Context, json: String): File {
        val dir = File(context.filesDir, "beta_reports").apply { mkdirs() }
        val out = File(dir, "beta_diagnostic_${System.currentTimeMillis()}.json")
        out.writeText(json, Charsets.UTF_8)
        return out
    }
}
