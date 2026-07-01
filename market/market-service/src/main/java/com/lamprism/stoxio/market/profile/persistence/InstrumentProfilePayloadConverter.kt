package com.lamprism.stoxio.market.profile.persistence

import com.lamprism.stoxio.market.profile.InstrumentProfilePayload
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraintsProfile
import com.lamprism.stoxio.market.profile.TradeUnknownConstraints
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.node.ObjectNode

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
        return objectMapper.readValue(compatiblePayload(dbData), InstrumentProfilePayload::class.java)
    }

    private fun compatiblePayload(payload: String): String {
        val node = objectMapper.readTree(payload)
        if (!node.isObject()) {
            return payload
        }
        val root = node as ObjectNode
        if (root.has("profileType")) {
            return payload
        }
        val existingType = root.path("kind").asString("")
        if (existingType.isNotBlank()) {
            root.put("profileType", existingType)
            root.remove("kind")
            return objectMapper.writeValueAsString(root)
        }
        val profileType = profileTypeOf(root) ?: return payload
        root.put("profileType", profileType)
        return objectMapper.writeValueAsString(root)
    }

    private fun profileTypeOf(root: ObjectNode): String? {
        if (root.has("constraints")) {
            return "TRADE_CONSTRAINTS"
        }
        if (root.has("schedule")) {
            return "FEE_SCHEDULE"
        }
        if (root.has("spec")) {
            return "CONTRACT_SPEC"
        }
        return null
    }

    private fun unknownTradeConstraints(): InstrumentTradeConstraintsProfile {
        return InstrumentTradeConstraintsProfile(TradeUnknownConstraints())
    }
}
