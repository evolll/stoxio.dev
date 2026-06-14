package com.lamprism.stoxio.config

/**
 * Fluent builder for [DefaultAttributedConfigSpecification].
 *
 * @author RollW
 */
class ConfigSpecificationBuilder<T, V>(private val key: ConfigKey<T, V>) {
    private var defaults: List<Int> = emptyList()
    private var valueEntries: List<V?> = emptyList()
    private var defaultValue: T? = null
    private var required: Boolean = false
    private var description: ConfigDescription = ConfigDescription.EMPTY
    private var secret: Boolean = false
    private var supportedSources: List<ConfigSource> = ConfigSource.VALUES

    @Suppress("UNCHECKED_CAST")
    fun defaultValue(value: T): ConfigSpecificationBuilder<T, V> {
        this.defaultValue = value
        this.defaults = listOf(0)
        this.valueEntries = listOf(value as V?)
        return this
    }

    fun valueEntries(vararg entries: V?): ConfigSpecificationBuilder<T, V> {
        this.valueEntries = entries.toList()
        return this
    }

    fun valueEntries(entries: List<V?>): ConfigSpecificationBuilder<T, V> {
        this.valueEntries = entries
        return this
    }

    fun required(): ConfigSpecificationBuilder<T, V> {
        this.required = true
        return this
    }

    fun description(desc: ConfigDescription): ConfigSpecificationBuilder<T, V> {
        this.description = desc
        return this
    }

    fun description(desc: String): ConfigSpecificationBuilder<T, V> {
        this.description = ConfigDescription.text(desc)
        return this
    }

    fun secret(): ConfigSpecificationBuilder<T, V> {
        this.secret = true
        return this
    }

    fun secret(value: Boolean): ConfigSpecificationBuilder<T, V> {
        this.secret = value
        return this
    }

    fun supportedSources(vararg sources: ConfigSource): ConfigSpecificationBuilder<T, V> {
        this.supportedSources = sources.toList()
        return this
    }

    fun supportedSources(sources: List<ConfigSource>): ConfigSpecificationBuilder<T, V> {
        this.supportedSources = sources
        return this
    }

    fun build(): AttributedConfigSpecification<T, V> = DefaultAttributedConfigSpecification(
        key = key,
        defaults = defaults,
        valueEntries = valueEntries,
        defaultValue = defaultValue,
        isRequired = required,
        description = description,
        secret = secret,
        supportedSources = supportedSources,
    )
}
