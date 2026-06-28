package com.lamprism.stoxio.portfolio.event.persistence

import com.lamprism.stoxio.portfolio.event.PortfolioEventPayload
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Converts portfolio event payloads to the text snapshot stored in portfolio_event.
 *
 * @author RollW
 */
@Converter
@Component
class PortfolioEventPayloadConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<PortfolioEventPayload?, String?> {
    override fun convertToDatabaseColumn(attribute: PortfolioEventPayload?): String? {
        return attribute?.let { objectMapper.writeValueAsString(it) }
    }

    override fun convertToEntityAttribute(dbData: String?): PortfolioEventPayload? {
        if (dbData.isNullOrBlank()) {
            return null
        }
        return objectMapper.readValue(dbData, PortfolioEventPayload::class.java)
    }
}
