package com.lamprism.stoxio.agent.model.persistence

import com.lamprism.stoxio.agent.model.AiModelConnection
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import org.junit.jupiter.api.Test
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.json.JsonMapper

/**
 * Verifies polymorphic model connection persistence and legacy mock migration.
 *
 * @author RollW
 */
class AiModelConnectionConverterTest {

    private val objectMapper: ObjectMapper = JsonMapper.builder()
        .findAndAddModules()
        .build()

    private val converter = AiModelConnectionConverter(objectMapper)

    @Test
    fun `serializes mock settings as one typed connection`() {
        val connection = AiModelConnection.Mock(
            inputTokens = 101,
            outputTokens = 202,
            responseText = "configured response",
            responseDelayMillis = 25,
        )

        val payload = converter.convertToDatabaseColumn(connection)
        val restored = converter.convertToEntityAttribute(payload)

        assertFalse(payload.contains("\"mock\":"))
        assertIs<AiModelConnection.Mock>(restored)
        assertEquals(connection, restored)
    }

    @Test
    fun `reads legacy nested mock settings`() {
        val payload = """
            {
              "provider": "mock",
              "baseUrl": "mock://local",
              "modelName": "mock",
              "mock": {
                "inputTokens": 7,
                "outputTokens": 11,
                "responseText": "legacy response",
                "responseDelayMillis": 13
              }
            }
        """.trimIndent()

        val restored = assertIs<AiModelConnection.Mock>(converter.convertToEntityAttribute(payload))

        assertEquals(7, restored.inputTokens)
        assertEquals(11, restored.outputTokens)
        assertEquals("legacy response", restored.responseText)
        assertEquals(13, restored.responseDelayMillis)
    }

    @Test
    fun `round trips openai compatible connection`() {
        val connection = AiModelConnection.OpenAiCompatible(
            provider = "openai",
            baseUrl = "https://api.openai.com/v1",
            apiKey = "secret",
            modelName = "gpt-4o-mini",
        )

        val restored = converter.convertToEntityAttribute(converter.convertToDatabaseColumn(connection))

        assertEquals(connection, restored)
    }
}
