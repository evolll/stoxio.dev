package com.lamprism.stoxio.agent.model.persistence

import com.lamprism.stoxio.agent.model.AiModelConnection
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Persists model connection settings as JSON.
 *
 * @author RollW
 */
@Converter
@Component
class AiModelConnectionConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<AiModelConnection, String> {

    override fun convertToDatabaseColumn(attribute: AiModelConnection?): String =
        objectMapper.writeValueAsString(attribute ?: AiModelConnection())

    override fun convertToEntityAttribute(dbData: String?): AiModelConnection {
        if (dbData.isNullOrBlank()) {
            return AiModelConnection()
        }
        return objectMapper.readValue(dbData, AiModelConnection::class.java)
    }
}
