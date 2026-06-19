package com.lamprism.stoxio.market.persistence

import com.lamprism.stoxio.market.InstrumentId
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter

/**
 * Persists an [InstrumentId] as its canonical "TYPE.REGION.code" string and reads it back.
 *
 * Registered with `autoApply = true`, so every entity field typed as [InstrumentId] is converted
 * automatically without a per-field `@Convert`. This keeps the raw canonical string confined to the
 * storage boundary: application code passes the typed id everywhere, and only this converter (and the
 * column itself) ever sees the string form.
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
