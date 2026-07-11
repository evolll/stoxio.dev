package com.lamprism.stoxio.market.facts.persistence

import com.lamprism.stoxio.market.facts.InstrumentSnapshotPayload
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Converts typed instrument snapshot payloads to their JSON storage representation.
 *
 * @author RollW
 */
@Converter
@Component
class InstrumentSnapshotPayloadConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<InstrumentSnapshotPayload, String> {

    override fun convertToDatabaseColumn(attribute: InstrumentSnapshotPayload?): String {
        requireNotNull(attribute) { "Instrument snapshot payload is required." }
        return objectMapper.writeValueAsString(attribute)
    }

    override fun convertToEntityAttribute(dbData: String?): InstrumentSnapshotPayload {
        require(!dbData.isNullOrBlank()) { "Instrument snapshot payload is required." }
        return objectMapper.readValue(dbData, InstrumentSnapshotPayload::class.java)
    }
}
