package com.lamprism.stoxio.config

/**
 * Configuration value that keeps every contributing source layer. The effective value is the
 * non-null layer with the highest source priority.
 *
 * @author RollW
 */
class LayeredConfigValue<T, V>(
    override val specification: ConfigSpecification<T, V>,
    val layers: List<ConfigValue<T, V>>,
) : ConfigValue<T, V> {

    private val effective: ConfigValue<T, V>? =
        layers.filter { it.value != null }.maxByOrNull { it.source.ordinal }

    override val value: T? get() = effective?.value

    override val source: ConfigSource get() = effective?.source ?: ConfigSource.NONE
}
