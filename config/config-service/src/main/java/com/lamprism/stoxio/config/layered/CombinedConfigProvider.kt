package com.lamprism.stoxio.config.layered

import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.config.ConfigReader
import com.lamprism.stoxio.config.ConfigSource
import com.lamprism.stoxio.config.ConfigSpecification
import com.lamprism.stoxio.config.ConfigValue
import com.lamprism.stoxio.config.ConfigWriter
import com.lamprism.stoxio.config.LayeredConfigValue
import com.lamprism.stoxio.config.SnapshotConfigValue

/**
 * Combines multiple [ConfigReader] and [ConfigWriter] instances into a single [ConfigProvider] with layered source resolution.
 * Higher-priority sources override lower ones.
 *
 * @author RollW
 */
class CombinedConfigProvider(
    private val readers: List<ConfigReader>,
    private val writers: List<ConfigWriter> = emptyList(),
) : ConfigProvider {
    override val metadata: ConfigReader.Metadata
        get() {
            val allPaths = readers.flatMap { it.metadata.paths }
            return ConfigReader.Metadata("CombinedConfigProvider", allPaths)
        }

    override fun get(key: String): String? {
        for (reader in readers) {
            val value = reader[key]
            if (value != null) {
                return value
            }
        }
        return null
    }

    override fun get(key: String, defaultValue: String?): String? {
        return get(key) ?: defaultValue
    }

    override fun <T, V> get(specification: ConfigSpecification<T, V>): T? =
        getValue(specification).value

    override fun <T, V> get(specification: ConfigSpecification<T, V>, defaultValue: T): T {
        return get(specification) ?: defaultValue
    }

    override fun <T, V> getValue(specification: ConfigSpecification<T, V>): ConfigValue<T, V> {
        val layers = mutableListOf<ConfigValue<T, V>>()
        for (reader in readers) {
            when (val resolved = reader.getValue(specification)) {
                is LayeredConfigValue<T, V> -> layers.addAll(resolved.layers)
                else -> layers.add(resolved)
            }
        }
        layers.add(SnapshotConfigValue(specification.defaultValue, ConfigSource.NONE, specification))
        return LayeredConfigValue(specification, layers)
    }

    override fun list(specifications: List<ConfigSpecification<*, *>>): List<ConfigValue<*, *>> {
        return specifications.map { getValue(it) }
    }

    override fun set(key: String, value: String?): ConfigSource {
        for (writer in writers) {
            if (writer.supports(key)) {
                return writer.set(key, value)
            }
        }
        return ConfigSource.NONE
    }

    override fun <T, V> set(spec: ConfigSpecification<T, V>, value: T?): ConfigSource {
        for (writer in writers) {
            if (writer.supports(spec.key.name)) {
                return writer.set(spec, value)
            }
        }
        return ConfigSource.NONE
    }

    override fun <T, V> reset(spec: ConfigSpecification<T, V>): ConfigSource {
        var last = ConfigSource.NONE
        for (writer in writers) {
            if (writer.supports(spec.key.name)) {
                last = writer.reset(spec)
            }
        }
        return last
    }

    override fun supports(key: String): Boolean = writers.any { it.supports(key) }
}
