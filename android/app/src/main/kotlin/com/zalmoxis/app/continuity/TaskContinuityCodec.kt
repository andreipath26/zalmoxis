package com.zalmoxis.app.continuity

import kotlinx.serialization.json.*

/** Versioned, strict JSON codec. Unknown fields are rejected to prevent silent data loss. */
object TaskContinuityCodec {
    private const val SCHEMA_VERSION = 1L
    private val json = Json { prettyPrint = false }
    private val rootFields = setOf("schema_version", "thread")
    private val threadFields = setOf("id", "continuity_key", "title", "created_at_epoch_ms", "updated_at_epoch_ms", "status", "version", "inputs", "context")
    private val inputFields = setOf("id", "text", "title", "payload_ref", "provenance", "metadata")
    private val provenanceFields = setOf("source", "source_id", "received_at_epoch_ms", "origin", "mime_type", "uri", "metadata")
    private val contextFields = setOf("objective", "supporting_text", "references", "source_inputs", "source_kinds", "metadata")

    fun encode(thread: TaskThread): String {
        TaskContinuityValidator.validate(thread)
        val root = buildJsonObject {
            put("schema_version", JsonPrimitive(SCHEMA_VERSION))
            put("thread", threadJson(thread))
        }
        return json.encodeToString(JsonElement.serializer(), root)
    }

    fun decode(serialized: String): TaskThread {
        val root = json.parseToJsonElement(serialized) as? JsonObject ?: error("Task continuity document must be an object.")
        require(root.keys == rootFields) { "Task continuity document fields do not match schema." }
        require(root.requiredLong("schema_version") == SCHEMA_VERSION) { "Unsupported task continuity schema version." }
        val thread = parseThread(root["thread"] as? JsonObject ?: error("Missing task thread."))
        TaskContinuityValidator.validate(thread)
        return thread
    }

    private fun threadJson(thread: TaskThread) = buildJsonObject {
        put("id", thread.id); put("continuity_key", thread.continuityKey); put("title", thread.title)
        put("created_at_epoch_ms", JsonPrimitive(thread.createdAtEpochMs)); put("updated_at_epoch_ms", JsonPrimitive(thread.updatedAtEpochMs))
        put("status", thread.status.name); put("version", JsonPrimitive(thread.version))
        put("inputs", JsonArray(thread.inputs.map(::inputJson))); put("context", contextJson(thread.context))
    }

    private fun inputJson(input: TaskInput) = buildJsonObject {
        put("id", input.id); putNullable("text", input.text); putNullable("title", input.title); putNullable("payload_ref", input.payloadRef)
        put("provenance", provenanceJson(input.provenance)); put("metadata", stringMap(input.metadata))
    }

    private fun provenanceJson(value: TaskProvenance) = buildJsonObject {
        put("source", value.source.name); putNullable("source_id", value.sourceId); put("received_at_epoch_ms", JsonPrimitive(value.receivedAtEpochMs))
        putNullable("origin", value.origin); putNullable("mime_type", value.mimeType); putNullable("uri", value.uri); put("metadata", stringMap(value.metadata))
    }

    private fun contextJson(value: TaskContext) = buildJsonObject {
        put("objective", value.objective); put("supporting_text", JsonArray(value.supportingText.map(::JsonPrimitive)))
        put("references", JsonArray(value.references.map(::JsonPrimitive))); put("source_inputs", JsonArray(value.sourceInputs.map(::JsonPrimitive)))
        put("source_kinds", JsonArray(value.sourceKinds.map { JsonPrimitive(it.name) })); put("metadata", stringMap(value.metadata))
    }

    private fun parseThread(value: JsonObject): TaskThread {
        require(value.keys == threadFields) { "Task thread fields do not match schema." }
        val inputs = value.requiredArray("inputs").map { parseInput(it as? JsonObject ?: error("Invalid task input.")) }
        return TaskThread(value.requiredString("id"), value.requiredString("continuity_key"), value.requiredString("title"), value.requiredLong("created_at_epoch_ms"), value.requiredLong("updated_at_epoch_ms"),
            enumValue(value.requiredString("status")), inputs, parseContext(value["context"] as? JsonObject ?: error("Invalid task context.")), value.requiredLong("version"))
    }

    private fun parseInput(value: JsonObject): TaskInput {
        require(value.keys == inputFields) { "Task input fields do not match schema." }
        return TaskInput(value.requiredString("id"), value.optionalString("text"), value.optionalString("title"), value.optionalString("payload_ref"), parseProvenance(value["provenance"] as? JsonObject ?: error("Invalid provenance.")), parseMap(value["metadata"]))
    }

    private fun parseProvenance(value: JsonObject): TaskProvenance {
        require(value.keys == provenanceFields) { "Provenance fields do not match schema." }
        return TaskProvenance(enumValue(value.requiredString("source")), value.optionalString("source_id"), value.requiredLong("received_at_epoch_ms"), value.optionalString("origin"), value.optionalString("mime_type"), value.optionalString("uri"), parseMap(value["metadata"]))
    }

    private fun parseContext(value: JsonObject): TaskContext {
        require(value.keys == contextFields) { "Task context fields do not match schema." }
        fun strings(key: String) = value.requiredArray(key).map { (it as? JsonPrimitive)?.content ?: error("Invalid context list.") }
        return TaskContext(value.requiredString("objective"), strings("supporting_text"), strings("references"), strings("source_inputs"), strings("source_kinds").map { enumValue<TaskInputSource>(it) }, parseMap(value["metadata"]))
    }

    private inline fun <reified T : Enum<T>> enumValue(value: String): T = enumValues<T>().firstOrNull { it.name == value } ?: error("Unsupported enum value: $value")
    private fun stringMap(value: Map<String, String>) = buildJsonObject { value.toSortedMap().forEach { (key, item) -> put(key, item) } }
    private fun parseMap(value: JsonElement?): Map<String, String> = (value as? JsonObject ?: error("Invalid metadata map.")).mapValues { (_, item) -> (item as? JsonPrimitive)?.content ?: error("Invalid metadata value.") }
    private fun JsonObject.requiredString(key: String) = (this[key] as? JsonPrimitive)?.content ?: error("Missing string field: $key")
    private fun JsonObject.optionalString(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.requiredLong(key: String) = (this[key] as? JsonPrimitive)?.content?.toLongOrNull() ?: error("Missing integer field: $key")
    private fun JsonObject.requiredArray(key: String) = this[key] as? JsonArray ?: error("Missing array field: $key")
    private fun JsonObjectBuilder.putNullable(key: String, value: String?) { if (value == null) put(key, JsonNull) else put(key, value) }
}
