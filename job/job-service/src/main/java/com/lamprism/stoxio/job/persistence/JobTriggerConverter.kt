package com.lamprism.stoxio.job.persistence

import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Converts job triggers to their JSON snapshot.
 *
 * @author RollW
 */
@Converter
@Component
class JobTriggerConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<JobTrigger, String> {
    override fun convertToDatabaseColumn(attribute: JobTrigger?): String {
        val trigger = attribute ?: JobTrigger(type = JobTriggerType.ONCE)
        return objectMapper.writeValueAsString(trigger)
    }

    override fun convertToEntityAttribute(dbData: String?): JobTrigger {
        if (dbData.isNullOrBlank()) {
            return JobTrigger(type = JobTriggerType.ONCE)
        }
        return objectMapper.readValue(dbData, JobTrigger::class.java)
    }
}
