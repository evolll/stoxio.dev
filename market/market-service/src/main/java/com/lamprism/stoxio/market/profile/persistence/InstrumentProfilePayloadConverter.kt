package com.lamprism.stoxio.market.profile.persistence

import com.lamprism.stoxio.market.profile.InstrumentProfilePayload
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraintsProfile
import com.lamprism.stoxio.market.profile.TradeUnknownConstraints
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Converts typed instrument profile payloads to the JSON text stored in the profile table.
 *
 * @author RollW
 */
@Converter
@Component
class InstrumentProfilePayloadConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<InstrumentProfilePayload, String> {
    override fun convertToDatabaseColumn(attribute: InstrumentProfilePayload?): String {
        return objectMapper.writeValueAsString(attribute ?: unknownTradeConstraints())
    }

    override fun convertToEntityAttribute(dbData: String?): InstrumentProfilePayload {
        if (dbData.isNullOrBlank()) {
            return unknownTradeConstraints()
        }
        return objectMapper.readValue(dbData, InstrumentProfilePayload::class.java)
    }

    private fun unknownTradeConstraints(): InstrumentTradeConstraintsProfile {
        return InstrumentTradeConstraintsProfile(TradeUnknownConstraints())
    }
}
