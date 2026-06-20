package com.lamprism.stoxio.agent.schedule.persistence

import com.lamprism.stoxio.agent.schedule.TaskTrigger
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * @author RollW
 */
@Converter
@Component
class TaskTriggerConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<TaskTrigger, String> {

    override fun convertToDatabaseColumn(attribute: TaskTrigger?): String =
        objectMapper.writeValueAsString(attribute)

    override fun convertToEntityAttribute(dbData: String?): TaskTrigger? {
        if (dbData.isNullOrBlank()) {
            return null
        }
        return objectMapper.readValue(dbData, TaskTrigger::class.java)
    }
}
