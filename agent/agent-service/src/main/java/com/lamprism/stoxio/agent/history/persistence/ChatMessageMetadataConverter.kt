package com.lamprism.stoxio.agent.history.persistence

import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * @author RollW
 */
@Converter
@Component
class ChatMessageMetadataConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<ChatMessageMetadata?, String?> {

    override fun convertToDatabaseColumn(attribute: ChatMessageMetadata?): String? =
        attribute?.let { objectMapper.writeValueAsString(it) }

    override fun convertToEntityAttribute(dbData: String?): ChatMessageMetadata? {
        if (dbData.isNullOrBlank()) {
            return null
        }
        return objectMapper.readValue(dbData, ChatMessageMetadata::class.java)
    }
}
