package com.zalmoxis.app.spaces

import java.util.UUID

/** Thread-safe in-memory repository useful for previews and deterministic unit tests. */
class InMemorySpaceRepository : SpaceRepository {
    private val spaces = linkedMapOf<String, Space>()

    @Synchronized
    override fun create(draft: SpaceDraft, nowMillis: Long): SpaceResult<Space> = guarded {
        val valid = SpaceValidator.draft(draft)
        val id = UUID.randomUUID().toString()
        val created = Space(
            id = id,
            title = valid.title,
            description = valid.description,
            instructions = valid.instructions,
            memoryScope = valid.memoryScope,
            attachedJobIds = valid.attachedJobIds,
            activity = listOf(activity(SpaceActivityType.CREATED, "Space created", nowMillis)),
            archived = false,
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis,
        )
        spaces[id] = created
        SpaceResult.Success(created)
    }

    @Synchronized
    override fun update(spaceId: String, update: SpaceUpdate, nowMillis: Long): SpaceResult<Space> = guarded {
        SpaceValidator.id(spaceId)
        val current = spaces[spaceId] ?: return@guarded failure(SpaceError.NotFound(spaceId))
        val valid = SpaceValidator.update(update)
        val changed = current.copy(
            title = valid.title ?: current.title,
            description = valid.description ?: current.description,
            instructions = valid.instructions ?: current.instructions,
            memoryScope = valid.memoryScope ?: current.memoryScope,
            attachedJobIds = valid.attachedJobIds ?: current.attachedJobIds,
            activity = current.activity + activity(SpaceActivityType.UPDATED, "Space updated", nowMillis),
            updatedAtMillis = nowMillis,
        )
        spaces[spaceId] = changed
        SpaceResult.Success(changed)
    }

    @Synchronized
    override fun archive(spaceId: String, nowMillis: Long): SpaceResult<Space> = setArchived(spaceId, true, nowMillis)

    @Synchronized
    override fun unarchive(spaceId: String, nowMillis: Long): SpaceResult<Space> = setArchived(spaceId, false, nowMillis)

    @Synchronized
    override fun get(spaceId: String): SpaceResult<Space> = try {
        SpaceValidator.id(spaceId)
        spaces[spaceId]?.let { SpaceResult.Success(it) } ?: SpaceResult.Failure(SpaceError.NotFound(spaceId))
    } catch (error: InvalidSpaceException) {
        SpaceResult.Failure(error.error)
    }

    @Synchronized
    override fun list(includeArchived: Boolean): SpaceResult<List<Space>> =
        SpaceResult.Success(spaces.values.filter { includeArchived || !it.archived }.sortedForDisplay())

    private fun setArchived(spaceId: String, archived: Boolean, nowMillis: Long): SpaceResult<Space> = guarded {
        SpaceValidator.id(spaceId)
        val current = spaces[spaceId] ?: return@guarded failure(SpaceError.NotFound(spaceId))
        if (current.archived == archived) return@guarded SpaceResult.Success(current)
        val type = if (archived) SpaceActivityType.ARCHIVED else SpaceActivityType.UNARCHIVED
        val changed = current.copy(
            archived = archived,
            activity = current.activity + activity(type, if (archived) "Space archived" else "Space restored", nowMillis),
            updatedAtMillis = nowMillis,
        )
        spaces[spaceId] = changed
        SpaceResult.Success(changed)
    }

    private fun activity(type: SpaceActivityType, summary: String, nowMillis: Long) = SpaceActivity(
        id = UUID.randomUUID().toString(), type = type, summary = summary, occurredAtMillis = nowMillis,
    )
}

internal fun List<Space>.sortedForDisplay(): List<Space> = sortedWith(
    compareByDescending<Space> { it.updatedAtMillis }.thenBy { it.title.lowercase() }.thenBy { it.id },
)

internal inline fun <T> guarded(block: () -> SpaceResult<T>): SpaceResult<T> = try {
    block()
} catch (error: InvalidSpaceException) {
    SpaceResult.Failure(error.error)
} catch (error: IllegalArgumentException) {
    SpaceResult.Failure(SpaceError.InvalidInput("input", error.message ?: "invalid value"))
}

internal fun <T> failure(error: SpaceError): SpaceResult<T> = SpaceResult.Failure(error)
