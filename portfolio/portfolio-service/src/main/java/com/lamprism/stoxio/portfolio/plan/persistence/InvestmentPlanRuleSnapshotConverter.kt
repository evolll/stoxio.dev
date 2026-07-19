package com.lamprism.stoxio.portfolio.plan.persistence

import com.lamprism.stoxio.portfolio.plan.InvestmentPlanRuleSnapshot
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Converts a typed investment plan rule snapshot to its JSON representation.
 *
 * @author RollW
 */
@Converter
@Component
class InvestmentPlanRuleSnapshotConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<InvestmentPlanRuleSnapshot?, String?> {
    override fun convertToDatabaseColumn(attribute: InvestmentPlanRuleSnapshot?): String? {
        return attribute?.let { objectMapper.writeValueAsString(it) }
    }

    override fun convertToEntityAttribute(dbData: String?): InvestmentPlanRuleSnapshot? {
        if (dbData.isNullOrBlank()) {
            return null
        }
        return objectMapper.readValue(dbData, InvestmentPlanRuleSnapshot::class.java)
    }
}
