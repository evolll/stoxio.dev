package com.lamprism.stoxio.agent.schedule.persistence

import com.lamprism.stoxio.agent.schedule.TaskAction
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * @author RollW
 */
@Converter
@Component
class TaskActionConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<TaskAction, String> {

    override fun convertToDatabaseColumn(attribute: TaskAction?): String =
        objectMapper.writeValueAsString(attribute)

    override fun convertToEntityAttribute(dbData: String?): TaskAction? {
        if (dbData.isNullOrBlank()) {
            return null
        }
        return objectMapper.readValue(dbData, TaskAction::class.java)
    }
}
