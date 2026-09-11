package com.lamprism.stoxio.agent.model.persistence

import com.lamprism.stoxio.agent.model.AiModelConnection
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.node.ObjectNode

/**
 * Persists polymorphic model connection settings as JSON.
 *
 * Existing mock records used a nested "mock" object. They are flattened while being read so the
 * database can migrate to the typed connection hierarchy without a schema migration.
 *
 * @author RollW
 */
@Converter
@Component
class AiModelConnectionConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<AiModelConnection, String> {

    override fun convertToDatabaseColumn(attribute: AiModelConnection?): String {
        return objectMapper.writeValueAsString(attribute ?: AiModelConnection.OpenAiCompatible())
    }

    override fun convertToEntityAttribute(dbData: String?): AiModelConnection {
        if (dbData.isNullOrBlank()) {
            return AiModelConnection.OpenAiCompatible()
        }
        return objectMapper.readValue(compatibleConnection(dbData), AiModelConnection::class.java)
    }

    private fun compatibleConnection(payload: String): String {
        val node = objectMapper.readTree(payload)
        if (!node.isObject()) {
            return payload
        }
        val root = node as ObjectNode
        val provider = root.path("provider").asString("")
        if (!provider.equals(AiModelConnection.Mock.PROVIDER_NAME, ignoreCase = true)) {
            return payload
        }

        val legacyMock = root.get("mock")
        if (legacyMock?.isObject == true) {
            val legacySettings = legacyMock as ObjectNode
            copyIfMissing(root, legacySettings, "inputTokens")
            copyIfMissing(root, legacySettings, "outputTokens")
            copyIfMissing(root, legacySettings, "responseText")
            copyIfMissing(root, legacySettings, "responseDelayMillis")
            root.remove("mock")
            root.remove("baseUrl")
            root.remove("apiKey")
        }
        root.put("provider", AiModelConnection.Mock.PROVIDER_NAME)
        return objectMapper.writeValueAsString(root)
    }

    private fun copyIfMissing(target: ObjectNode, source: ObjectNode, fieldName: String) {
        if (!target.has(fieldName) && source.has(fieldName)) {
            val value: JsonNode? = source.get(fieldName)
            target.set(fieldName, value)
        }
    }
}
