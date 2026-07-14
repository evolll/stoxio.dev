package com.lamprism.stoxio.market.instrument.catalog

import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Persists versioned instrument catalog metadata as JSON.
 *
 * @author RollW
 */
@Converter
@Component
class InstrumentCatalogMetadataConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<InstrumentCatalogMetadata, String> {

    override fun convertToDatabaseColumn(attribute: InstrumentCatalogMetadata?): String {
        val metadata = attribute ?: InstrumentCatalogMetadata()
        validate(metadata)
        return objectMapper.writeValueAsString(metadata)
    }

    override fun convertToEntityAttribute(dbData: String?): InstrumentCatalogMetadata {
        require(!dbData.isNullOrBlank()) {
            "Stored instrument catalog metadata must not be blank."
        }
        val metadata = objectMapper.readValue(dbData, InstrumentCatalogMetadata::class.java)
        validate(metadata)
        return metadata
    }

    private fun validate(metadata: InstrumentCatalogMetadata) {
        require(metadata.schemaVersion == InstrumentCatalogMetadata.CURRENT_SCHEMA_VERSION) {
            "Unsupported instrument catalog metadata schema version ${metadata.schemaVersion}."
        }
    }
}
