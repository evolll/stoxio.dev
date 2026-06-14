package com.lamprism.stoxio.agent.history.persistence

import com.lamprism.stoxio.agent.history.ChatMessageContent
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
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
        if (dbData.isNullOrBlank() || dbData == "{}") return ChatMessageContent()
        return objectMapper.readValue(dbData, ChatMessageContent::class.java)
    }
}
