package com.lamprism.stoxio.market.persistence

import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.ObjectMapper

/**
 * Persists a `Map<String, String>` as a JSON object string and reads it back.
 *
 * Not auto-applied: opt in per field with `@Convert(converter = StringMapAttributeConverter::class)`.
 *
 * @author RollW
 */
@Converter
@Component
class StringMapAttributeConverter(
    private val mapper: ObjectMapper,
) : AttributeConverter<Map<String, String>, String> {

    private val mapType = object : TypeReference<Map<String, String>>() {}

    override fun convertToDatabaseColumn(attribute: Map<String, String>?): String {
        if (attribute.isNullOrEmpty()) {
            return "{}"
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
