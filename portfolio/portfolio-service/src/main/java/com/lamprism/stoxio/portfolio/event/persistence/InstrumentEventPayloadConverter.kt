package com.lamprism.stoxio.portfolio.event.persistence

import com.lamprism.stoxio.portfolio.event.InstrumentEventPayload
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Converts instrument event payloads to the text snapshot stored in instrument_event.
 *
 * @author RollW
 */
@Converter
@Component
class InstrumentEventPayloadConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<InstrumentEventPayload?, String?> {
    override fun convertToDatabaseColumn(attribute: InstrumentEventPayload?): String? {
        return attribute?.let { objectMapper.writeValueAsString(it) }
    }

    override fun convertToEntityAttribute(dbData: String?): InstrumentEventPayload? {
        if (dbData.isNullOrBlank()) {
            return null
        }
        return objectMapper.readValue(dbData, InstrumentEventPayload::class.java)
    }
}
