package com.zalmoxis.app.spaces

/** A durable project-like workspace owned by the local user. */
data class Space(
    val id: String,
    val title: String,
    val description: String,
    val instructions: String,
    val memoryScope: String,
    val attachedJobIds: Set<String>,
    val activity: List<SpaceActivity>,
    val archived: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

data class SpaceDraft(
    val title: String,
    val description: String = "",
    val instructions: String = "",
    val memoryScope: String = "",
    val attachedJobIds: Set<String> = emptySet(),
)

data class SpaceUpdate(
    val title: String? = null,
    val description: String? = null,
    val instructions: String? = null,
    val memoryScope: String? = null,
    val attachedJobIds: Set<String>? = null,
)

enum class SpaceActivityType {
    CREATED,
    UPDATED,
    ARCHIVED,
    UNARCHIVED,
}

data class SpaceActivity(
    val id: String,
    val type: SpaceActivityType,
    val summary: String,
    val occurredAtMillis: Long,
)

sealed class SpaceResult<out T> {
    data class Success<T>(val value: T) : SpaceResult<T>()
    data class Failure(val error: SpaceError) : SpaceResult<Nothing>()
}

sealed class SpaceError {
    data class InvalidInput(val field: String, val reason: String) : SpaceError()
    data class NotFound(val spaceId: String) : SpaceError()
    data class StorageFailure(val reason: String, val cause: Throwable? = null) : SpaceError()
}

class InvalidSpaceException(val error: SpaceError.InvalidInput) : IllegalArgumentException(
    "${error.field}: ${error.reason}",
)

interface SpaceRepository {
    fun create(draft: SpaceDraft, nowMillis: Long = System.currentTimeMillis()): SpaceResult<Space>
    fun update(spaceId: String, update: SpaceUpdate, nowMillis: Long = System.currentTimeMillis()): SpaceResult<Space>
    fun archive(spaceId: String, nowMillis: Long = System.currentTimeMillis()): SpaceResult<Space>
    fun unarchive(spaceId: String, nowMillis: Long = System.currentTimeMillis()): SpaceResult<Space>
    fun get(spaceId: String): SpaceResult<Space>
    fun list(includeArchived: Boolean = false): SpaceResult<List<Space>>
}

internal object SpaceValidator {
    private const val MAX_TITLE = 120
    private const val MAX_DESCRIPTION = 4_000
    private const val MAX_INSTRUCTIONS = 8_000
    private const val MAX_MEMORY_SCOPE = 240
    private const val MAX_JOB_ID = 160

    fun draft(draft: SpaceDraft): SpaceDraft {
        val title = required("title", draft.title, MAX_TITLE)
        val description = bounded("description", draft.description, MAX_DESCRIPTION)
        val instructions = bounded("instructions", draft.instructions, MAX_INSTRUCTIONS)
        val memoryScope = bounded("memoryScope", draft.memoryScope, MAX_MEMORY_SCOPE)
        val jobs = draft.attachedJobIds.map { required("attachedJobId", it, MAX_JOB_ID) }.toSet()
        return SpaceDraft(title, description, instructions, memoryScope, jobs)
    }

    fun update(update: SpaceUpdate): SpaceUpdate {
        val title = update.title?.let { required("title", it, MAX_TITLE) }
        val description = update.description?.let { bounded("description", it, MAX_DESCRIPTION) }
        val instructions = update.instructions?.let { bounded("instructions", it, MAX_INSTRUCTIONS) }
        val memoryScope = update.memoryScope?.let { bounded("memoryScope", it, MAX_MEMORY_SCOPE) }
        val jobs = update.attachedJobIds?.map { required("attachedJobId", it, MAX_JOB_ID) }?.toSet()
        return SpaceUpdate(title, description, instructions, memoryScope, jobs)
    }

    fun id(id: String) {
        required("spaceId", id, 160)
    }

    private fun required(field: String, value: String, maxLength: Int): String {
        val normalized = value.trim()
        if (normalized.isEmpty()) throw InvalidSpaceException(SpaceError.InvalidInput(field, "must not be blank"))
        if (normalized.length > maxLength) {
            throw InvalidSpaceException(SpaceError.InvalidInput(field, "must be at most $maxLength characters"))
        }
        return normalized
    }

    private fun bounded(field: String, value: String, maxLength: Int): String {
        if (value.length > maxLength) {
            throw InvalidSpaceException(SpaceError.InvalidInput(field, "must be at most $maxLength characters"))
        }
        return value.trim()
    }
}
