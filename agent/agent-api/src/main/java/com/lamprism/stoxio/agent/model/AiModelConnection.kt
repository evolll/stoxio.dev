package com.lamprism.stoxio.agent.model

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

/**
 * Connection configuration for one model implementation.
 *
 * The provider discriminator selects the complete connection shape. Provider-specific settings
 * belong to the selected subtype instead of being optional fields on every connection.
 *
 * @author RollW
 */
@JsonTypeInfo(
    use = JsonTypeInfo.Id.NAME,
    include = JsonTypeInfo.As.EXISTING_PROPERTY,
    property = "provider",
    visible = true,
    defaultImpl = AiModelConnection.OpenAiCompatible::class,
)
@JsonSubTypes(
    JsonSubTypes.Type(value = AiModelConnection.Mock::class, name = AiModelConnection.Mock.PROVIDER_NAME),
)
sealed interface AiModelConnection {

    val provider: String
    val modelName: String

    /**
     * Connection settings for an OpenAI-compatible endpoint.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    data class OpenAiCompatible(
        override val provider: String = DEFAULT_PROVIDER,
        val baseUrl: String = "",
        val apiKey: String? = null,
        override val modelName: String = "",
    ) : AiModelConnection {

        companion object {
            const val DEFAULT_PROVIDER: String = "openai"
        }
    }

    /**
     * Deterministic local model settings used for development and credit-accounting tests.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    data class Mock(
        override val modelName: String = "mock",
        val inputTokens: Int = DEFAULT_INPUT_TOKENS,
        val outputTokens: Int = DEFAULT_OUTPUT_TOKENS,
        val responseText: String? = null,
        val responseDelayMillis: Long = DEFAULT_RESPONSE_DELAY_MILLIS,
    ) : AiModelConnection {
        override val provider: String = PROVIDER_NAME

        init {
            require(inputTokens >= 0) { "Mock input token count must not be negative." }
            require(outputTokens >= 0) { "Mock output token count must not be negative." }
            require(responseText == null || responseText.length <= MAX_RESPONSE_TEXT_LENGTH) {
                "Mock response text must not exceed $MAX_RESPONSE_TEXT_LENGTH characters."
            }
            require(responseDelayMillis in 0..MAX_RESPONSE_DELAY_MILLIS) {
                "Mock response delay must be between 0 and $MAX_RESPONSE_DELAY_MILLIS milliseconds."
            }
        }

        companion object {
            const val PROVIDER_NAME: String = "mock"
            const val DEFAULT_INPUT_TOKENS: Int = 32
            const val DEFAULT_OUTPUT_TOKENS: Int = 16
            const val DEFAULT_RESPONSE_DELAY_MILLIS: Long = 0
            const val MAX_RESPONSE_TEXT_LENGTH: Int = 20_000
            const val MAX_RESPONSE_DELAY_MILLIS: Long = 60_000
        }
    }
}
