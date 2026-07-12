package com.lamprism.stoxio.agent.model.persistence

import com.lamprism.stoxio.agent.model.AiModelPricing
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Persists model pricing settings as JSON.
 *
 * @author RollW
 */
@Converter
@Component
class AiModelPricingConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<AiModelPricing, String> {

    override fun convertToDatabaseColumn(attribute: AiModelPricing?): String =
        objectMapper.writeValueAsString(attribute ?: AiModelPricing())

    override fun convertToEntityAttribute(dbData: String?): AiModelPricing {
        if (dbData.isNullOrBlank()) {
            return AiModelPricing()
        }
        return objectMapper.readValue(dbData, AiModelPricing::class.java)
    }
}
