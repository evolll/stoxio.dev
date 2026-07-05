package com.lamprism.stoxio.market.composition.persistence

import com.lamprism.stoxio.market.composition.CompositionMetadata
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Converts structured composition metadata to the JSON text stored in the composition table.
 *
 * @author RollW
 */
@Converter
@Component
class CompositionMetadataAttributeConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<CompositionMetadata, String> {

    override fun convertToDatabaseColumn(attribute: CompositionMetadata?): String {
        return objectMapper.writeValueAsString(attribute ?: CompositionMetadata())
    }

    override fun convertToEntityAttribute(dbData: String?): CompositionMetadata {
        if (dbData.isNullOrBlank()) {
            return CompositionMetadata()
        }
        return runCatching { objectMapper.readValue(dbData, CompositionMetadata::class.java) }
            .getOrDefault(CompositionMetadata())
    }
}
