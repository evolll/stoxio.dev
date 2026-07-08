package com.lamprism.stoxio.job.persistence

import com.lamprism.stoxio.job.JobResult
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Converts structured job results to JSON.
 *
 * @author RollW
 */
@Converter
@Component
class JobResultConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<JobResult?, String?> {
    override fun convertToDatabaseColumn(attribute: JobResult?): String? {
        return attribute?.let { objectMapper.writeValueAsString(it) }
    }

    override fun convertToEntityAttribute(dbData: String?): JobResult? {
        if (dbData.isNullOrBlank()) {
            return null
        }
        return objectMapper.readValue(dbData, JobResult::class.java)
    }
}
