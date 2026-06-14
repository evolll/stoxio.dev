package com.lamprism.stoxio.config

/**
 * Concrete [AttributedConfigSpecification] backed by plain constructor arguments.
 *
 * @author RollW
 */
data class DefaultAttributedConfigSpecification<T, V>(
    override val key: ConfigKey<T, V>,
    override val defaults: List<Int>,
    override val valueEntries: List<V?>,
    override val defaultValue: T?,
    override val isRequired: Boolean,
    override val description: ConfigDescription,
    override val secret: Boolean,
    override val supportedSources: List<ConfigSource>,
) : AttributedConfigSpecification<T, V> {
    override fun get(index: Int): V? = valueEntries.getOrNull(index)

    override fun hasValue(value: V?): Boolean = valueEntries.contains(value)

    override fun allowAnyValue(): Boolean = valueEntries.isEmpty()
}
