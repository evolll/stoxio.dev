package com.lamprism.stoxio.agent.model.persistence

import com.lamprism.stoxio.agent.model.AiModelExecution
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Persists model execution settings as JSON.
 *
 * @author RollW
 */
@Converter
@Component
class AiModelExecutionConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<AiModelExecution, String> {

    override fun convertToDatabaseColumn(attribute: AiModelExecution?): String =
        objectMapper.writeValueAsString(attribute ?: AiModelExecution())

    override fun convertToEntityAttribute(dbData: String?): AiModelExecution {
        if (dbData.isNullOrBlank()) {
            return AiModelExecution()
        }
        return objectMapper.readValue(dbData, AiModelExecution::class.java)
    }
}
