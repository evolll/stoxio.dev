package com.lamprism.stoxio.config

/**
 * A resolved configuration value with its source and the specification it was resolved against.
 *
 * @author RollW
 */
interface ConfigValue<T, V> {
    val value: T?
    val source: ConfigSource
    val specification: ConfigSpecification<T, V>
}
