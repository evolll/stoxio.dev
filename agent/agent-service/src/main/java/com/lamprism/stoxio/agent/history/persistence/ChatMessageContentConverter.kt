package com.lamprism.stoxio.agent.history.persistence

import com.lamprism.stoxio.agent.history.ChatMessageContent
import com.lamprism.stoxio.agent.history.ContentBlock
import com.lamprism.stoxio.agent.history.ContentBlockType
import com.lamprism.stoxio.agent.history.ContentBlocks
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * @author RollW
 */
@Converter
@Component
class ChatMessageContentConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<ChatMessageContent, String> {

    override fun convertToDatabaseColumn(attribute: ChatMessageContent?): String =
        if (attribute == null) "{}" else objectMapper.writeValueAsString(attribute)

    override fun convertToEntityAttribute(dbData: String?): ChatMessageContent {
        if (dbData.isNullOrBlank() || dbData == "{}") {
            return ChatMessageContent()
        }
        val root = objectMapper.readTree(dbData)
        val blocks = root.path("blocks")
        if (!blocks.isArray) {
            return ChatMessageContent()
        }
        return ChatMessageContent(blocks.mapNotNull { node -> readBlock(node) })
    }

    private fun readBlock(node: JsonNode): ContentBlock? =
        when (ContentBlockType.fromValue(node.path("type").asString())) {
            ContentBlockType.TEXT -> ContentBlocks.text(node.path("text").asString(""))
            ContentBlockType.THINKING -> ContentBlocks.thinking(node.path("text").asString(""))
            ContentBlockType.TOOL_CALL -> ContentBlocks.toolCall(
                toolCallId = nullableText(node.path("toolCallId")),
                toolName = node.path("toolName").asString(""),
                toolArgs = node.path("toolArgs").asString(""),
            )

            ContentBlockType.TOOL_RESULT -> ContentBlocks.toolResult(
                toolCallId = nullableText(node.path("toolCallId")),
                toolName = node.path("toolName").asString(""),
                toolResult = node.path("toolResult").asString(""),
                isError = nullableBoolean(node.path("isError")),
            )

            ContentBlockType.MODEL_CONTEXT -> ContentBlocks.modelContext(node.path("text").asString(""))

            null -> null
        }

    private fun nullableText(node: JsonNode): String? =
        if (node.isMissingNode || node.isNull) null else node.asString()

    private fun nullableBoolean(node: JsonNode): Boolean? =
        if (node.isMissingNode || node.isNull) null else node.asBoolean()
}
