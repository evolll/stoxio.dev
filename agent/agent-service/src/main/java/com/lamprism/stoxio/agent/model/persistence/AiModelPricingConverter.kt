package com.lamprism.stoxio.agent.model.persistence

import com.lamprism.stoxio.agent.model.AiModelPricing
import com.lamprism.stoxio.agent.credit.AiCreditAmount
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
        val pricing = objectMapper.readTree(dbData)
        val inputMicros = pricing.get("inputCreditMicrosPer1k")
        val outputMicros = pricing.get("outputCreditMicrosPer1k")
        if (inputMicros != null && outputMicros != null) {
            return AiModelPricing(inputMicros.asLong(), outputMicros.asLong())
        }
        return AiModelPricing(
            inputCreditMicrosPer1k = Math.multiplyExact(
                pricing.get("inputCreditCostPer1k")?.asLong() ?: 0L,
                AiCreditAmount.MICROS_PER_CREDIT,
            ),
            outputCreditMicrosPer1k = Math.multiplyExact(
                pricing.get("outputCreditCostPer1k")?.asLong() ?: 0L,
                AiCreditAmount.MICROS_PER_CREDIT,
            ),
        )
    }
}
