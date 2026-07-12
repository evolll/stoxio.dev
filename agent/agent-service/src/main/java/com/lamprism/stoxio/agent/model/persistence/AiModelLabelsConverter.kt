package com.lamprism.stoxio.agent.model.persistence

import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.ObjectMapper

/**
 * Persists localized labels as a JSON object.
 *
 * @author RollW
 */
@Converter
@Component
class AiModelLabelsConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<Map<String, String>, String> {

    private val mapType = object : TypeReference<Map<String, String>>() {}

    override fun convertToDatabaseColumn(attribute: Map<String, String>?): String =
        objectMapper.writeValueAsString(attribute ?: emptyMap<String, String>())

    override fun convertToEntityAttribute(dbData: String?): Map<String, String> {
        if (dbData.isNullOrBlank()) {
            return emptyMap()
        }
        return objectMapper.readValue(dbData, mapType)
    }
}
