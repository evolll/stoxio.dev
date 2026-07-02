package com.lamprism.stoxio.agent.snapshot

import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import java.time.Instant
import java.time.LocalDate
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.node.ObjectNode

/**
 * Converts directive snapshot payloads to the JSON text stored in the snapshot table.
 *
 * @author RollW
 */
@Converter
@Component
class DirectiveSnapshotPayloadConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<DirectiveSnapshotPayload, String> {

    override fun convertToDatabaseColumn(attribute: DirectiveSnapshotPayload?): String {
        return objectMapper.writeValueAsString(attribute ?: fallbackPayload())
    }

    override fun convertToEntityAttribute(dbData: String?): DirectiveSnapshotPayload {
        if (dbData.isNullOrBlank()) {
            return fallbackPayload()
        }
        return objectMapper.readValue(compatiblePayload(dbData), DirectiveSnapshotPayload::class.java)
    }

    private fun compatiblePayload(payload: String): String {
        val node = objectMapper.readTree(payload)
        if (!node.isObject()) {
            return payload
        }
        val root = node as ObjectNode
        val mode = root.path("mode").asString("")
        if (mode.isBlank()) {
            return payload
        }
        val normalized = DirectiveSnapshotPayloadMode.of(mode).name
        if (normalized == mode) {
            return payload
        }
        root.put("mode", normalized)
        return objectMapper.writeValueAsString(root)
    }

    companion object {
        fun fallbackPayload(): TemporalDirectiveSnapshotPayload {
            return TemporalDirectiveSnapshotPayload(
                asOf = Instant.EPOCH,
                asOfDate = LocalDate.EPOCH,
            )
        }
    }
}
