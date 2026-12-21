package com.zalmoxis.app.continuity

import org.junit.Assert.*
import org.junit.Test

class TaskContinuityTest {
    private val provenance = TaskProvenance(TaskInputSource.CHAT, sourceId = "conversation-1", receivedAtEpochMs = 1_000, origin = "chat")

    @Test fun allEntryPointsNormalizeIntoOneOrderedContext() {
        val backend = TaskContinuityBackend(nowEpochMs = { 2_000 }, idFactory = { "thread-1" })
        val thread = backend.start(TaskInputs.chat("chat-1", "Prepare the report", 1_000), "report")
        backend.append(thread.id, TaskInputs.voice("voice-1", "Use the latest figures", 1_100))
        backend.append(thread.id, TaskInputs.shareIn("share-1", title = "Source notes", contentUri = "content://notes/1", receivedAtEpochMs = 1_200))
        backend.append(thread.id, TaskInputs.document("document-1", documentRef = "file://report.pdf", receivedAtEpochMs = 1_300))
        val result = backend.append(thread.id, TaskInputs.notification("notification-1", "Deadline moved", 1_400))

        assertEquals("Prepare the report", result.context.objective)
        assertEquals(listOf("chat-1", "voice-1", "share-1", "document-1", "notification-1"), result.context.sourceInputs)
        assertEquals(setOf(TaskInputSource.CHAT, TaskInputSource.VOICE, TaskInputSource.SHARE_IN, TaskInputSource.DOCUMENT, TaskInputSource.NOTIFICATION), result.context.sourceKinds.toSet())
        assertEquals(listOf("content://notes/1", "file://report.pdf"), result.context.references)
    }

    @Test fun codecRoundTripPreservesProvenanceAndProducesStableJson() {
        val thread = TaskContinuityBackend(idFactory = { "thread-1" }, nowEpochMs = { 1_000 })
            .start(TaskInput("input-1", text = "Do the thing", payloadRef = "content://x", provenance = provenance.copy(metadata = mapOf("provider" to "android")), metadata = mapOf("confidence" to "high")), "task")
        val encoded = TaskContinuityCodec.encode(thread)
        val decoded = TaskContinuityCodec.decode(encoded)
        assertEquals(thread, decoded)
        assertEquals(encoded, TaskContinuityCodec.encode(decoded))
        assertTrue(encoded.contains("\"source\":\"CHAT\""))
    }

    @Test fun duplicateInputsAreIdempotentButConflictingIdsFail() {
        val input = TaskInput("same", text = "Keep this", provenance = provenance)
        val base = TaskContinuityBackend(idFactory = { "thread-1" }, nowEpochMs = { 2_000 }).start(input, "task")
        val duplicate = TaskThreadMerger.merge(base, base.copy(inputs = base.inputs + input))
        assertEquals(1, duplicate.inputs.size)
        assertThrows(IllegalArgumentException::class.java) {
            TaskThreadMerger.merge(base, base.copy(inputs = base.inputs + input.copy(text = "Tampered")))
        }
    }

    @Test fun unrelatedThreadsCannotBeMergedAndArchivedThreadsCannotReceiveInput() {
        val first = TaskContinuityBackend(idFactory = { "thread-1" }).start(TaskInput("one", text = "First", provenance = provenance), "first")
        val second = TaskContinuityBackend(idFactory = { "thread-2" }).start(TaskInput("two", text = "Second", provenance = provenance), "second")
        assertThrows(IllegalArgumentException::class.java) { TaskThreadMerger.merge(first, second) }
        assertThrows(IllegalArgumentException::class.java) { TaskThreadMerger.merge(first.copy(status = TaskThreadStatus.ARCHIVED), first) }
    }

    @Test fun strictCodecRejectsUnknownFieldsAndInvalidContextOrder() {
        val thread = TaskContinuityBackend(idFactory = { "thread-1" }).start(TaskInput("one", text = "First", provenance = provenance), "first")
        val encoded = TaskContinuityCodec.encode(thread)
        assertThrows(IllegalArgumentException::class.java) {
            TaskContinuityCodec.decode(encoded.replace("\"thread\":{", "\"extra\":true,\"thread\":{"))
        }
        val invalid = thread.copy(context = thread.context.copy(sourceInputs = listOf("missing")))
        assertThrows(IllegalArgumentException::class.java) { TaskContinuityCodec.encode(invalid) }
    }

    @Test fun backendMergeIsIdempotentAndStatusChangesAreVersioned() {
        val backend = TaskContinuityBackend(idFactory = { "thread-1" }, nowEpochMs = { 2_000 })
        val original = backend.start(TaskInputs.chat("one", "First", 1_000), "same")
        val imported = original.copy(inputs = original.inputs + TaskInputs.notification("two", "Follow up", 1_100))
        val merged = backend.merge(original.id, imported)
        assertEquals(2, merged.inputs.size)
        assertEquals(2, merged.version)
        val paused = backend.setStatus(original.id, TaskThreadStatus.PAUSED)
        assertEquals(TaskThreadStatus.PAUSED, paused.status)
        assertEquals(3, paused.version)
        val archived = backend.setStatus(original.id, TaskThreadStatus.ARCHIVED)
        assertEquals(4, archived.version)
        assertThrows(IllegalArgumentException::class.java) { backend.setStatus(original.id, TaskThreadStatus.ACTIVE) }
    }
}
