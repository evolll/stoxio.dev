package com.lamprism.stoxio.agent.model

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

/**
 * Non-secret connection configuration shown to administrators.
 *
 * @author RollW
 */
@JsonTypeInfo(
    use = JsonTypeInfo.Id.NAME,
    include = JsonTypeInfo.As.EXISTING_PROPERTY,
    property = "provider",
    visible = true,
    defaultImpl = AiModelConnectionInfo.OpenAiCompatible::class,
)
@JsonSubTypes(
    JsonSubTypes.Type(value = AiModelConnectionInfo.Mock::class, name = AiModelConnection.Mock.PROVIDER_NAME),
)
sealed interface AiModelConnectionInfo {

    val provider: String
    val modelName: String

    /**
     * Non-secret view of an OpenAI-compatible connection.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    data class OpenAiCompatible(
        override val provider: String,
        val baseUrl: String,
        override val modelName: String,
    ) : AiModelConnectionInfo

    /**
     * Non-secret view of a deterministic local model connection.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    data class Mock(

        override val modelName: String,
        val inputTokens: Int,
        val outputTokens: Int,
        val responseText: String?,
        val responseDelayMillis: Long,
    ) : AiModelConnectionInfo {
        override val provider: String = AiModelConnection.Mock.PROVIDER_NAME
    }

    companion object {

        fun from(connection: AiModelConnection): AiModelConnectionInfo {
            return when (connection) {
                is AiModelConnection.OpenAiCompatible -> OpenAiCompatible(
                    provider = connection.provider,
                    baseUrl = connection.baseUrl,
                    modelName = connection.modelName,
                )

                is AiModelConnection.Mock -> Mock(
                    modelName = connection.modelName,
                    inputTokens = connection.inputTokens,
                    outputTokens = connection.outputTokens,
                    responseText = connection.responseText,
                    responseDelayMillis = connection.responseDelayMillis,
                )
            }
        }
    }
}
