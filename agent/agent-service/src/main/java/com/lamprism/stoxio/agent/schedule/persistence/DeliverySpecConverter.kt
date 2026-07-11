package com.lamprism.stoxio.agent.schedule.persistence

import com.lamprism.stoxio.agent.schedule.DeliverySpec
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * @author RollW
 */
@Converter
@Component
class DeliverySpecConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<DeliverySpec, String> {

    override fun convertToDatabaseColumn(attribute: DeliverySpec?): String =
        objectMapper.writeValueAsString(DeliverySpec.of(attribute?.channels))

    override fun convertToEntityAttribute(dbData: String?): DeliverySpec {
        if (dbData.isNullOrBlank()) {
            return DeliverySpec()
        }
        return DeliverySpec.of(objectMapper.readValue(dbData, DeliverySpec::class.java).channels)
    }
}
