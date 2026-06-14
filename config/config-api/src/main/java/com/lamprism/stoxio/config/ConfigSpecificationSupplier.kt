package com.lamprism.stoxio.config

/**
 * Each domain module implements this to contribute its config keys to the aggregated system.
 *
 * @author RollW
 */
interface ConfigSpecificationSupplier {
    val specifications: List<AttributedConfigSpecification<*, *>>
}
