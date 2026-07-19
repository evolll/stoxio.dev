package com.lamprism.stoxio.portfolio.plan.persistence

import com.lamprism.stoxio.portfolio.plan.InvestmentPlanFailureDetails
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Converts structured investment plan failure details to JSON.
 *
 * @author RollW
 */
@Converter
@Component
class InvestmentPlanFailureDetailsConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<InvestmentPlanFailureDetails?, String?> {
    override fun convertToDatabaseColumn(attribute: InvestmentPlanFailureDetails?): String? {
        return attribute?.let { objectMapper.writeValueAsString(it) }
    }

    override fun convertToEntityAttribute(dbData: String?): InvestmentPlanFailureDetails? {
        if (dbData.isNullOrBlank()) {
            return null
        }
        return objectMapper.readValue(dbData, InvestmentPlanFailureDetails::class.java)
    }
}
