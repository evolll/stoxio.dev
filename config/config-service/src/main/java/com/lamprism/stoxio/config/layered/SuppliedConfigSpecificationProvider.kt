package com.lamprism.stoxio.config.layered

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigSpecificationProvider
import com.lamprism.stoxio.config.ConfigSpecificationSupplier

/**
 * Collects all [ConfigSpecificationSupplier] beans and aggregates their specifications into a single [ConfigSpecificationProvider].
 *
 * @author RollW
 */
class SuppliedConfigSpecificationProvider(
    suppliers: List<ConfigSpecificationSupplier>,
) : ConfigSpecificationProvider {
    private val byKey: Map<String, AttributedConfigSpecification<*, *>> = buildMap {
        suppliers.forEach { supplier ->
            supplier.specifications.forEach { spec ->
                put(spec.key.name, spec)
            }
        }
    }

    override fun getSpecification(key: String): AttributedConfigSpecification<*, *>? = byKey[key]
    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = byKey.values.toList()
}
