package com.lamprism.stoxio.market.persistence

import tools.jackson.core.type.TypeReference
import tools.jackson.databind.ObjectMapper

/**
 * Serializes the instrument metadata map to and from the JSON stored in the instrument.meta column.
 *
 * A plain helper rather than a Spring bean: it is a pure conversion with no injected collaborators.
 * Parsing is defensive so a malformed or absent column yields an empty map instead of failing a
 * read.
 *
 * @author RollW
 */
// TODO: remove, no need
object MetaJson {

    private val mapper = ObjectMapper()

    private val MAP_TYPE = object : TypeReference<Map<String, String>>() {}

    /**
     * Serializes [meta] to a JSON object string, or null when the map is empty so the column stays
     * null rather than holding an empty "{}".
     */
    fun write(meta: Map<String, String>): String? {
        if (meta.isEmpty()) {
            return null
        }
        return mapper.writeValueAsString(meta)
    }

    /**
     * Parses a JSON object string into a metadata map, returning an empty map when [json] is null,
     * blank or malformed.
     */
    fun parse(json: String?): Map<String, String> {
        if (json.isNullOrBlank()) {
            return emptyMap()
        }
        return runCatching { mapper.readValue(json, MAP_TYPE) }.getOrDefault(emptyMap())
    }
}
