package com.zalmoxis.app.spaces

import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.Base64
import java.util.Properties
import java.util.UUID

/**
 * Atomic, versioned local persistence for Spaces. The file is deliberately independent of
 * Android UI and databases so it remains usable by workers, services, and future KMP extraction.
 */
class DurableSpaceRepository(private val storeFile: File) : SpaceRepository {
    private val lock = Any()

    companion object {
        /** Uses a stable app-private filename suitable for Context.filesDir. */
        fun inAppFilesDirectory(filesDirectory: File): DurableSpaceRepository =
            DurableSpaceRepository(filesDirectory.resolve("spaces.store"))
    }

    init {
        storeFile.parentFile?.mkdirs()
    }

    override fun create(draft: SpaceDraft, nowMillis: Long): SpaceResult<Space> = mutate { spaces ->
        val valid = SpaceValidator.draft(draft)
        val id = UUID.randomUUID().toString()
        val space = Space(id, valid.title, valid.description, valid.instructions, valid.memoryScope,
            valid.attachedJobIds, listOf(newActivity(SpaceActivityType.CREATED, "Space created", nowMillis)),
            false, nowMillis, nowMillis)
        spaces[id] = space
        SpaceResult.Success(space)
    }

    override fun update(spaceId: String, update: SpaceUpdate, nowMillis: Long): SpaceResult<Space> = mutate { spaces ->
        SpaceValidator.id(spaceId)
        val current = spaces[spaceId] ?: return@mutate failure(SpaceError.NotFound(spaceId))
        val valid = SpaceValidator.update(update)
        val changed = current.copy(
            title = valid.title ?: current.title,
            description = valid.description ?: current.description,
            instructions = valid.instructions ?: current.instructions,
            memoryScope = valid.memoryScope ?: current.memoryScope,
            attachedJobIds = valid.attachedJobIds ?: current.attachedJobIds,
            activity = current.activity + newActivity(SpaceActivityType.UPDATED, "Space updated", nowMillis),
            updatedAtMillis = nowMillis,
        )
        spaces[spaceId] = changed
        SpaceResult.Success(changed)
    }

    override fun archive(spaceId: String, nowMillis: Long): SpaceResult<Space> = setArchived(spaceId, true, nowMillis)

    override fun unarchive(spaceId: String, nowMillis: Long): SpaceResult<Space> = setArchived(spaceId, false, nowMillis)

    override fun get(spaceId: String): SpaceResult<Space> = synchronized(lock) {
        try {
            SpaceValidator.id(spaceId)
            readAll()[spaceId]?.let { SpaceResult.Success(it) } ?: SpaceResult.Failure(SpaceError.NotFound(spaceId))
        } catch (error: InvalidSpaceException) {
            SpaceResult.Failure(error.error)
        } catch (error: IOException) {
            SpaceResult.Failure(SpaceError.StorageFailure("Unable to read Spaces", error))
        } catch (error: RuntimeException) {
            SpaceResult.Failure(SpaceError.StorageFailure("Spaces store is corrupt or unsupported", error))
        }
    }

    override fun list(includeArchived: Boolean): SpaceResult<List<Space>> = synchronized(lock) {
        try {
            SpaceResult.Success(readAll().values.filter { includeArchived || !it.archived }.sortedForDisplay())
        } catch (error: IOException) {
            SpaceResult.Failure(SpaceError.StorageFailure("Unable to read Spaces", error))
        } catch (error: RuntimeException) {
            SpaceResult.Failure(SpaceError.StorageFailure("Spaces store is corrupt or unsupported", error))
        }
    }

    private fun setArchived(spaceId: String, archived: Boolean, nowMillis: Long): SpaceResult<Space> = mutate { spaces ->
        SpaceValidator.id(spaceId)
        val current = spaces[spaceId] ?: return@mutate failure(SpaceError.NotFound(spaceId))
        if (current.archived == archived) return@mutate SpaceResult.Success(current)
        val type = if (archived) SpaceActivityType.ARCHIVED else SpaceActivityType.UNARCHIVED
        val changed = current.copy(
            archived = archived,
            activity = current.activity + newActivity(type, if (archived) "Space archived" else "Space restored", nowMillis),
            updatedAtMillis = nowMillis,
        )
        spaces[spaceId] = changed
        SpaceResult.Success(changed)
    }

    private fun <T> mutate(block: (LinkedHashMap<String, Space>) -> SpaceResult<T>): SpaceResult<T> = synchronized(lock) {
        try {
            val spaces = readAll()
            when (val result = block(spaces)) {
                is SpaceResult.Success -> {
                    writeAll(spaces)
                    result
                }
                is SpaceResult.Failure -> result
            }
        } catch (error: InvalidSpaceException) {
            SpaceResult.Failure(error.error)
        } catch (error: IOException) {
            SpaceResult.Failure(SpaceError.StorageFailure("Unable to persist Spaces", error))
        } catch (error: RuntimeException) {
            SpaceResult.Failure(SpaceError.StorageFailure("Unable to persist Spaces", error))
        }
    }

    private fun readAll(): LinkedHashMap<String, Space> {
        if (!storeFile.exists()) return linkedMapOf()
        val properties = Properties()
        storeFile.inputStream().use { properties.load(it) }
        require(properties.getProperty("schemaVersion") == SCHEMA_VERSION) { "Unsupported Spaces schema" }
        val ids = decodeList(properties.getProperty("spaceIds", ""))
        return ids.associateWithTo(LinkedHashMap()) { id -> decodeSpace(properties, id) }
    }

    private fun writeAll(spaces: Map<String, Space>) {
        val properties = Properties()
        properties["schemaVersion"] = SCHEMA_VERSION
        properties["spaceIds"] = encodeList(spaces.keys)
        spaces.values.forEach { space -> encodeSpace(properties, space) }
        val temp = File(storeFile.parentFile ?: File("."), ".${storeFile.name}.${UUID.randomUUID()}.tmp")
        try {
            temp.outputStream().use { properties.store(it, "Zalmoxis Spaces; do not edit while the app is running") }
            Files.move(temp.toPath(), storeFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                java.nio.file.StandardCopyOption.ATOMIC_MOVE)
        } catch (error: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), storeFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    private fun encodeSpace(properties: Properties, space: Space) {
        val prefix = "space.${key(space.id)}."
        properties[prefix + "title"] = encode(space.title)
        properties[prefix + "description"] = encode(space.description)
        properties[prefix + "instructions"] = encode(space.instructions)
        properties[prefix + "memoryScope"] = encode(space.memoryScope)
        properties[prefix + "jobIds"] = encodeList(space.attachedJobIds)
        properties[prefix + "archived"] = space.archived.toString()
        properties[prefix + "createdAtMillis"] = space.createdAtMillis.toString()
        properties[prefix + "updatedAtMillis"] = space.updatedAtMillis.toString()
        properties[prefix + "activityIds"] = encodeList(space.activity.map { it.id })
        space.activity.forEach { entry ->
            val activityPrefix = "$prefix.activity.${key(entry.id)}."
            properties[activityPrefix + "type"] = entry.type.name
            properties[activityPrefix + "summary"] = encode(entry.summary)
            properties[activityPrefix + "occurredAtMillis"] = entry.occurredAtMillis.toString()
        }
    }

    private fun decodeSpace(properties: Properties, id: String): Space {
        val prefix = "space.${key(id)}."
        val activityIds = decodeList(properties.getRequired(prefix + "activityIds"))
        val activity = activityIds.map { activityId ->
            val activityPrefix = "$prefix.activity.${key(activityId)}."
            SpaceActivity(activityId, SpaceActivityType.valueOf(properties.getRequired(activityPrefix + "type")),
                decode(properties.getRequired(activityPrefix + "summary")),
                properties.getRequired(activityPrefix + "occurredAtMillis").toLong())
        }
        return Space(id, decode(properties.getRequired(prefix + "title")), decode(properties.getRequired(prefix + "description")),
            decode(properties.getRequired(prefix + "instructions")), decode(properties.getRequired(prefix + "memoryScope")),
            decodeList(properties.getRequired(prefix + "jobIds")).toSet(), activity,
            properties.getRequired(prefix + "archived").toBooleanStrict(),
            properties.getRequired(prefix + "createdAtMillis").toLong(), properties.getRequired(prefix + "updatedAtMillis").toLong())
    }

    private fun newActivity(type: SpaceActivityType, summary: String, nowMillis: Long) =
        SpaceActivity(UUID.randomUUID().toString(), type, summary, nowMillis)

    private fun key(value: String) = encode(value)
    private fun encode(value: String): String = Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(StandardCharsets.UTF_8))
    private fun decode(value: String): String = String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8)
    private fun encodeList(values: Collection<String>) = values.joinToString(",") { encode(it) }
    private fun decodeList(value: String) = if (value.isEmpty()) emptyList() else value.split(',').map(::decode)
    private fun Properties.getRequired(key: String) = getProperty(key) ?: throw IOException("Missing Spaces property: $key")

    private companion object { const val SCHEMA_VERSION = "1" }
}
