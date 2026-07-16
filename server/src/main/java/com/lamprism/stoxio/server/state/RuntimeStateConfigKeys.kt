package com.lamprism.stoxio.server.state

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import org.springframework.stereotype.Component

/**
 * Configuration for the node-local runtime state store.
 *
 * @author RollW
 */
@Component
object RuntimeStateConfigKeys : ConfigSpecificationSupplier {
    const val DEFAULT_PATH = "data/runtime.state"

    @JvmField
    val PATH: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("runtime.state.path"))
            .defaultValue(DEFAULT_PATH)
            .description("Path of the node-local runtime state file. A restart is required after changing it.")
            .build()

    override val specifications: List<AttributedConfigSpecification<*, *>> = listOf(PATH)
}
