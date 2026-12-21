package com.zalmoxis.app.continuity

/** Deterministic, conflict-safe merge rules for task threads. */
internal object TaskThreadMerger {
    fun merge(left: TaskThread, right: TaskThread, nowEpochMs: Long = System.currentTimeMillis()): TaskThread {
        TaskContinuityValidator.validate(left)
        // Callers may provide a thread snapshot with new inputs but a stale derived context.
        // Inputs are the source of truth; normalize before validating and merging.
        val normalizedRight = right.copy(context = TaskContextNormalizer.from(right.inputs))
        TaskContinuityValidator.validateMergeCandidate(normalizedRight)
        require(left.id == right.id) { "Only inputs belonging to the same thread may be merged." }
        require(left.continuityKey == normalizedRight.continuityKey) { "Thread continuity keys do not match." }
        require(left.status != TaskThreadStatus.ARCHIVED && normalizedRight.status != TaskThreadStatus.ARCHIVED) {
            "Archived threads cannot receive new inputs."
        }

        val byId = LinkedHashMap<String, TaskInput>()
        (left.inputs + normalizedRight.inputs).forEach { input ->
            val previous = byId[input.id]
            if (previous == null) byId[input.id] = input
            else require(stableInputFingerprint(previous) == stableInputFingerprint(input)) {
                "Input id collision contains different content: ${input.id}"
            }
        }
        val inputs = byId.values.sortedWith(compareBy<TaskInput> { it.provenance.receivedAtEpochMs }.thenBy { it.id })
        require(inputs.size <= TaskContinuityLimits.MAX_INPUTS) { "Task thread contains too many inputs." }
        val updated = maxOf(left.updatedAtEpochMs, normalizedRight.updatedAtEpochMs, nowEpochMs)
        val status = when {
            left.status == TaskThreadStatus.COMPLETED || normalizedRight.status == TaskThreadStatus.COMPLETED -> TaskThreadStatus.COMPLETED
            left.status == TaskThreadStatus.PAUSED || normalizedRight.status == TaskThreadStatus.PAUSED -> TaskThreadStatus.PAUSED
            else -> TaskThreadStatus.ACTIVE
        }
        return left.copy(
            title = chooseTitle(left, normalizedRight, inputs), updatedAtEpochMs = updated, status = status,
            inputs = inputs, context = TaskContextNormalizer.from(inputs),
            version = maxOf(left.version, normalizedRight.version) + 1,
        )
    }

    private fun chooseTitle(left: TaskThread, right: TaskThread, inputs: List<TaskInput>): String {
        val candidates = listOf(left.title, right.title) + inputs.mapNotNull { it.title }
        return candidates.map { it.trim() }.filter { it.isNotBlank() }.minByOrNull { it.length }?.take(120) ?: "New task"
    }
}

internal object TaskContinuityValidator {
    /** Validates an incoming merge snapshot while allowing duplicate identical input IDs;
     * the merger performs the idempotent/conflict check itself. */
    fun validateMergeCandidate(thread: TaskThread) {
        require(thread.id.isSafeId()) { "Invalid task thread id." }
        require(thread.continuityKey.isNotBlank() && thread.continuityKey.length <= 256) { "Invalid continuity key." }
        require(thread.title.isNotBlank() && thread.title.length <= TaskContinuityLimits.MAX_TITLE_LENGTH) { "Invalid task thread title." }
        require(thread.createdAtEpochMs > 0 && thread.updatedAtEpochMs >= thread.createdAtEpochMs) { "Invalid thread timestamps." }
        require(thread.version > 0) { "Invalid thread version." }
        require(thread.inputs.size <= TaskContinuityLimits.MAX_INPUTS) { "Too many task inputs." }
        thread.inputs.forEach { validate(it) }
        validateMap(thread.context.metadata)
    }

    fun validate(thread: TaskThread) {
        require(thread.id.isSafeId()) { "Invalid task thread id." }
        require(thread.continuityKey.isNotBlank() && thread.continuityKey.length <= 256) { "Invalid continuity key." }
        require(thread.title.isNotBlank() && thread.title.length <= TaskContinuityLimits.MAX_TITLE_LENGTH) { "Invalid task thread title." }
        require(thread.createdAtEpochMs > 0 && thread.updatedAtEpochMs >= thread.createdAtEpochMs) { "Invalid thread timestamps." }
        require(thread.version > 0) { "Invalid thread version." }
        require(thread.inputs.size <= TaskContinuityLimits.MAX_INPUTS) { "Too many task inputs." }
        require(thread.inputs.map { it.id }.toSet().size == thread.inputs.size) { "Task input ids must be unique." }
        thread.inputs.forEach { validate(it) }
        require(thread.context.sourceInputs == thread.inputs.sortedWith(compareBy<TaskInput> { it.provenance.receivedAtEpochMs }.thenBy { it.id }).map { it.id }) {
            "Task context source order does not match task inputs."
        }
        require(thread.context.sourceKinds.distinct().size == thread.context.sourceKinds.size) { "Task context source kinds must be unique." }
        validateMap(thread.context.metadata)
    }

    fun validate(input: TaskInput) {
        require(input.id.isSafeId()) { "Invalid task input id." }
        require(input.text == null || input.text.length <= TaskContinuityLimits.MAX_TEXT_LENGTH) { "Task input text is too large." }
        require(input.title == null || input.title.length <= TaskContinuityLimits.MAX_TITLE_LENGTH) { "Task input title is too large." }
        require(input.payloadRef == null || input.payloadRef.length <= TaskContinuityLimits.MAX_REFERENCE_LENGTH) { "Task payload reference is too large." }
        validate(input.provenance)
        validateMap(input.metadata)
    }

    fun validate(provenance: TaskProvenance) {
        require(provenance.receivedAtEpochMs > 0) { "Invalid provenance timestamp." }
        listOf(provenance.sourceId, provenance.origin, provenance.mimeType, provenance.uri).forEach {
            require(it == null || it.length <= TaskContinuityLimits.MAX_REFERENCE_LENGTH) { "Provenance field is too large." }
        }
        validateMap(provenance.metadata)
    }

    private fun validateMap(values: Map<String, String>) {
        require(values.size <= TaskContinuityLimits.MAX_MAP_ENTRIES) { "Too many metadata entries." }
        values.forEach { (key, value) ->
            require(key.isNotBlank() && key.length <= 256 && !key.any(Char::isISOControl)) { "Invalid metadata key." }
            require(value.length <= TaskContinuityLimits.MAX_MAP_VALUE_LENGTH && !value.any(Char::isISOControl)) { "Invalid metadata value." }
        }
    }
}
