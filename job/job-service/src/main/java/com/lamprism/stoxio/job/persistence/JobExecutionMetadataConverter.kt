package com.lamprism.stoxio.job.persistence

import com.lamprism.stoxio.job.JobExecutionMetadata
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Converts job execution metadata to JSON.
 *
 * @author RollW
 */
@Converter
@Component
class JobExecutionMetadataConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<JobExecutionMetadata, String> {
    override fun convertToDatabaseColumn(attribute: JobExecutionMetadata?): String {
        return objectMapper.writeValueAsString(attribute ?: JobExecutionMetadata())
    }

    override fun convertToEntityAttribute(dbData: String?): JobExecutionMetadata {
        if (dbData.isNullOrBlank()) {
            return JobExecutionMetadata()
        }
        return objectMapper.readValue(dbData, JobExecutionMetadata::class.java)
    }
}
