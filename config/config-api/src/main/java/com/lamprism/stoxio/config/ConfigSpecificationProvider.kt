package com.lamprism.stoxio.config

/**
 * Aggregates all [ConfigSpecificationSupplier] instances so the admin API and config bootstrap
 * can iterate every declared key.
 */
interface ConfigSpecificationProvider {
    val specifications: List<AttributedConfigSpecification<*, *>>
    fun getSpecification(key: String): AttributedConfigSpecification<*, *>?
}
