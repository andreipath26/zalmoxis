package com.zalmoxis.app.approval

import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Base64

interface ApprovalInboxPersistence {
    fun read(): ApprovalInboxState
    fun write(state: ApprovalInboxState)
}

class InMemoryApprovalInboxPersistence : ApprovalInboxPersistence {
    private var state = ApprovalInboxState()
    override fun read(): ApprovalInboxState = state
    override fun write(state: ApprovalInboxState) { this.state = state }
}

/** Atomic, versioned, private-file persistence. A corrupt file fails closed as an empty inbox. */
class FileApprovalInboxPersistence(private val file: File) : ApprovalInboxPersistence {
    override fun read(): ApprovalInboxState {
        if (!file.exists()) return ApprovalInboxState()
        return try { decode(file.readText(StandardCharsets.UTF_8)) } catch (_: Exception) { ApprovalInboxState() }
    }

    override fun write(state: ApprovalInboxState) {
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile ?: File("."), file.name + ".tmp")
        temporary.writeText(encode(state), StandardCharsets.UTF_8)
        check(temporary.renameTo(file)) { "Could not atomically persist approval inbox." }
    }

    private fun encode(state: ApprovalInboxState): String = buildString {
        appendLine("ZALMOXIS_APPROVAL_INBOX_V1")
        state.items.values.sortedBy { it.id }.forEach { item ->
            append("I|")
            listOf(item.id, item.revision.toString(), item.actionPreview, item.destination, item.payloadSummary,
                item.sourceEvidence.joinToString("\u001e"), item.payloadDigest, item.expiresAtMillis.toString(), item.status.name,
                item.createdAtMillis.toString(), item.updatedAtMillis.toString(), item.approvedAtMillis?.toString() ?: "",
                item.rejectedAtMillis?.toString() ?: "", item.auditReferences.joinToString("\u001e")).forEachIndexed { index, value ->
                if (index > 0) append('|')
                append(enc(value))
            }
            appendLine()
        }
        state.audit.forEach { entry ->
            append("A|")
            listOf(entry.reference, entry.approvalId, entry.revision.toString(), entry.transition.name, entry.payloadDigest,
                entry.actor, entry.atMillis.toString()).forEachIndexed { index, value ->
                if (index > 0) append('|')
                append(enc(value))
            }
            appendLine()
        }
    }

    private fun decode(text: String): ApprovalInboxState {
        val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
        require(lines.firstOrNull() == "ZALMOXIS_APPROVAL_INBOX_V1")
        val items = linkedMapOf<String, ApprovalItem>()
        val audit = mutableListOf<ApprovalAuditEntry>()
        lines.drop(1).forEach { line ->
            val parts = line.split('|')
            when (parts.firstOrNull()) {
                "I" -> {
                    require(parts.size == 15)
                    val v = parts.drop(1).map(::dec)
                    items[v[0]] = ApprovalItem(v[0], v[1].toInt(), v[2], v[3], v[4], splitList(v[5]), v[6], v[7].toLong(),
                        ApprovalStatus.valueOf(v[8]), v[9].toLong(), v[10].toLong(), v[11].ifEmpty { null }?.toLong(), v[12].ifEmpty { null }?.toLong(), splitList(v[13]))
                }
                "A" -> {
                    require(parts.size == 8)
                    val v = parts.drop(1).map(::dec)
                    audit += ApprovalAuditEntry(v[0], v[1], v[2].toInt(), ApprovalTransition.valueOf(v[3]), v[4], v[5], v[6].toLong())
                }
                else -> error("Unknown approval inbox record")
            }
        }
        return ApprovalInboxState(items, audit)
    }

    private fun enc(value: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(StandardCharsets.UTF_8))
    private fun dec(value: String) = String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8)
    private fun splitList(value: String) = if (value.isEmpty()) emptyList() else value.split("\u001e")
}
