package com.lamprism.stoxio.agent.schedule.persistence

import com.lamprism.stoxio.agent.schedule.TaskNotificationDelivery
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Converts task notification delivery summaries to JSON.
 *
 * @author RollW
 */
@Converter
@Component
class TaskNotificationDeliveryConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<TaskNotificationDelivery?, String?> {
    override fun convertToDatabaseColumn(attribute: TaskNotificationDelivery?): String? {
        return attribute?.let { objectMapper.writeValueAsString(it) }
    }

    override fun convertToEntityAttribute(dbData: String?): TaskNotificationDelivery? {
        if (dbData.isNullOrBlank()) {
            return null
        }
        return objectMapper.readValue(dbData, TaskNotificationDelivery::class.java)
    }
}
