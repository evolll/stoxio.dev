package com.lamprism.stoxio.market.board.persistence

import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.ObjectMapper

/**
 * Persists a `Map<String, String>` as a JSON object string and reads it back.
 *
 * Not auto-applied: opt in per field with `@Convert(converter = StringMapAttributeConverter::class)`.
 * A null or empty map maps to a null column so the database stays compact; reading back a null or
 * malformed column yields an empty map so callers never see null.
 *
 * @author RollW
 */
@Converter
class StringMapAttributeConverter : AttributeConverter<Map<String, String>, String> {

    private val mapper = ObjectMapper()

    private val mapType = object : TypeReference<Map<String, String>>() {}

    override fun convertToDatabaseColumn(attribute: Map<String, String>?): String? {
        if (attribute.isNullOrEmpty()) {
            return null
        }
        return mapper.writeValueAsString(attribute)
    }

    override fun convertToEntityAttribute(dbData: String?): Map<String, String> {
        if (dbData.isNullOrBlank()) {
            return emptyMap()
        }
        return runCatching { mapper.readValue(dbData, mapType) }.getOrDefault(emptyMap())
    }
}
