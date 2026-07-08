package com.lamprism.stoxio.job.persistence

import com.lamprism.stoxio.job.JobParameters
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Converts job parameters to their JSON snapshot.
 *
 * @author RollW
 */
@Converter
@Component
class JobParametersConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<JobParameters, String> {
    override fun convertToDatabaseColumn(attribute: JobParameters?): String {
        return objectMapper.writeValueAsString(attribute ?: JobParameters())
    }

    override fun convertToEntityAttribute(dbData: String?): JobParameters {
        if (dbData.isNullOrBlank()) {
            return JobParameters()
        }
        return objectMapper.readValue(dbData, JobParameters::class.java)
    }
}
