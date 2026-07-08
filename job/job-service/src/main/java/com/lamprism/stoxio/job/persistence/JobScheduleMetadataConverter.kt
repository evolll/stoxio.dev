package com.lamprism.stoxio.job.persistence

import com.lamprism.stoxio.job.JobScheduleMetadata
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Converts job schedule metadata to JSON.
 *
 * @author RollW
 */
@Converter
@Component
class JobScheduleMetadataConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<JobScheduleMetadata, String> {
    override fun convertToDatabaseColumn(attribute: JobScheduleMetadata?): String {
        return objectMapper.writeValueAsString(attribute ?: JobScheduleMetadata())
    }

    override fun convertToEntityAttribute(dbData: String?): JobScheduleMetadata {
        if (dbData.isNullOrBlank()) {
            return JobScheduleMetadata()
        }
        return objectMapper.readValue(dbData, JobScheduleMetadata::class.java)
    }
}
