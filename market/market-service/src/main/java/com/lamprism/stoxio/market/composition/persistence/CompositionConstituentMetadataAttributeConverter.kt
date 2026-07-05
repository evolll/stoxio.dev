package com.lamprism.stoxio.market.composition.persistence

import com.lamprism.stoxio.market.composition.CompositionConstituentMetadata
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Converts structured constituent metadata to the JSON text stored in the constituent table.
 *
 * @author RollW
 */
@Converter
@Component
class CompositionConstituentMetadataAttributeConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<CompositionConstituentMetadata, String> {

    override fun convertToDatabaseColumn(attribute: CompositionConstituentMetadata?): String {
        return objectMapper.writeValueAsString(attribute ?: CompositionConstituentMetadata())
    }

    override fun convertToEntityAttribute(dbData: String?): CompositionConstituentMetadata {
        if (dbData.isNullOrBlank()) {
            return CompositionConstituentMetadata()
        }
        return runCatching {
            objectMapper.readValue(dbData, CompositionConstituentMetadata::class.java)
        }.getOrDefault(CompositionConstituentMetadata())
    }
}
