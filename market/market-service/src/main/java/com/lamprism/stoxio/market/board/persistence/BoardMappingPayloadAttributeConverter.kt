package com.lamprism.stoxio.market.board.persistence

import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Converts board mapping metadata to the JSON text stored in the board mapping table.
 *
 * @author RollW
 */
@Converter
@Component
class BoardMappingPayloadAttributeConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<BoardMappingPayload, String> {

    override fun convertToDatabaseColumn(attribute: BoardMappingPayload?): String {
        val payload = attribute ?: BoardMappingPayload.EMPTY
        if (payload.kind == null) {
            return "{}"
        }
        return objectMapper.writeValueAsString(
            StoredPayload(kind = storedKind(payload.kind)),
        )
    }

    override fun convertToEntityAttribute(dbData: String?): BoardMappingPayload {
        if (dbData.isNullOrBlank()) {
            return BoardMappingPayload.EMPTY
        }
        val root = runCatching { objectMapper.readTree(dbData) }.getOrNull() ?: return BoardMappingPayload.EMPTY
        return BoardMappingPayload(kind = kindOf(root))
    }

    private fun kindOf(root: JsonNode): BoardMappingPayload.Kind? {
        val value = root.path("kind").asString("").trim()
        return when (value) {
            "classification-seed", "CLASSIFICATION_SEED" -> BoardMappingPayload.Kind.CLASSIFICATION_SEED
            else -> null
        }
    }

    private fun storedKind(kind: BoardMappingPayload.Kind): String =
        when (kind) {
            BoardMappingPayload.Kind.CLASSIFICATION_SEED -> "classification-seed"
        }

    private data class StoredPayload(
        val kind: String? = null,
    )
}
