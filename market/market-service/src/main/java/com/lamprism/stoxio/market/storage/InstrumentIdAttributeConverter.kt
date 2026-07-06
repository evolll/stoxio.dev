package com.lamprism.stoxio.market.storage

import com.lamprism.stoxio.market.InstrumentId
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter

/**
 * Persists an [InstrumentId] as its canonical "TYPE.REGION.code" string and reads it back.
 *
 * A null id maps to a null column and vice versa, so a nullable instrument reference round-trips
 * cleanly.
 *
 * @author RollW
 */
@Converter(autoApply = true)
class InstrumentIdAttributeConverter : AttributeConverter<InstrumentId, String> {

    override fun convertToDatabaseColumn(attribute: InstrumentId?): String? {
        return attribute?.canonical
    }

    override fun convertToEntityAttribute(dbData: String?): InstrumentId? {
        return dbData?.let { InstrumentId.parse(it) }
    }
}
