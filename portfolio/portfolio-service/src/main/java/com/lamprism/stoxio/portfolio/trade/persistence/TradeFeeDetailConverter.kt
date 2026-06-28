package com.lamprism.stoxio.portfolio.trade.persistence

import com.lamprism.stoxio.portfolio.trade.FeeDetail
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Converts trade fee details to the text snapshot stored in the trade table.
 *
 * @author RollW
 */
@Converter
@Component
class TradeFeeDetailConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<FeeDetail?, String?> {
    override fun convertToDatabaseColumn(attribute: FeeDetail?): String? {
        return attribute?.let { objectMapper.writeValueAsString(it) }
    }

    override fun convertToEntityAttribute(dbData: String?): FeeDetail? {
        if (dbData.isNullOrBlank()) {
            return null
        }
        return objectMapper.readValue(dbData, FeeDetail::class.java)
    }
}
