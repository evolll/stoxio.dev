package com.lamprism.stoxio.server.legal

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import org.springframework.stereotype.Component

/**
 * Configuration for the operator-managed legal document directory.
 *
 * @author RollW
 */
@Component
object LegalDocumentConfigKeys : ConfigSpecificationSupplier {
    const val DEFAULT_DIRECTORY = "data/legal"

    @JvmField
    val DIRECTORY: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("legal.documents.directory"))
            .defaultValue(DEFAULT_DIRECTORY)
            .description("Directory that stores editable legal documents and their catalog. A restart is required after changing it.")
            .build()

    override val specifications: List<AttributedConfigSpecification<*, *>> = listOf(DIRECTORY)
}
