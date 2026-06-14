package com.lamprism.stoxio.config

/**
 * Read-only snapshot of a resolved config value.
 *
 * @author RollW
 */
data class SnapshotConfigValue<T, V>(
    override val value: T?,
    override val source: ConfigSource,
    override val specification: ConfigSpecification<T, V>,
) : ConfigValue<T, V>
