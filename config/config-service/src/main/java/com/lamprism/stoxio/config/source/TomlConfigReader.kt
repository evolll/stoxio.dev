package com.lamprism.stoxio.config.source

import com.lamprism.stoxio.config.ConfigPath
import com.lamprism.stoxio.config.ConfigReader
import com.lamprism.stoxio.config.ConfigSource
import com.lamprism.stoxio.config.ConfigSpecification
import com.lamprism.stoxio.config.ConfigType
import com.lamprism.stoxio.config.ConfigValue
import com.lamprism.stoxio.config.SnapshotConfigValue
import java.io.InputStream
import tools.jackson.dataformat.toml.TomlMapper

/**
 * Reads configuration values from a TOML file.
 * Supports layered resolution with environment variable overrides.
 *
 * @author RollW
 */
class TomlConfigReader(inputStream: InputStream) : ConfigReader {
    override val metadata: ConfigReader.Metadata = ConfigReader.Metadata(
        name = "TomlConfigReader",
        paths = listOf(ConfigPath("config.toml", ConfigSource.LOCAL))
    )

    private val values: Map<String, Any> = load(inputStream)
    private fun load(inputStream: InputStream): Map<String, Any> {
        inputStream.use {
            @Suppress("UNCHECKED_CAST")
            return TOML_MAPPER.readValue(it, Map::class.java) as? Map<String, Any> ?: emptyMap()
        }
    }

    private fun readRaw(key: String): Any? {
        if (key.isEmpty()) {
            return null
        }
        values[key]?.let { return it }
        var current: Map<*, *> = values
        for (part in key.split('.')) {
            val next = current[part] ?: return null
            if (next is Map<*, *>) current = next else return next
        }
        return null
    }

    override fun get(key: String): String? {
        val raw = readRaw(key) ?: return null
        return raw.toString()
    }

    override fun get(key: String, defaultValue: String?): String? {
        return get(key) ?: defaultValue
    }

    override fun <T, V> get(specification: ConfigSpecification<T, V>): T? {
        val raw = readRaw(specification.key.name) ?: return null
        return convert(raw, specification)
    }

    override fun <T, V> get(specification: ConfigSpecification<T, V>, defaultValue: T): T {
        return get(specification) ?: defaultValue
    }

    override fun <T, V> getValue(specification: ConfigSpecification<T, V>): ConfigValue<T, V> =
        SnapshotConfigValue(get(specification), ConfigSource.LOCAL, specification)

    override fun list(specifications: List<ConfigSpecification<*, *>>): List<ConfigValue<*, *>> {
        return specifications.map { getValue(it) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T, V> convert(value: Any, spec: ConfigSpecification<T, V>): T? = when (spec.key.type) {
        ConfigType.STRING -> (value as? String ?: value.toString()) as T
        ConfigType.INT -> ((value as? Number)?.toInt() ?: (value as? String)?.toIntOrNull()) as T?
        ConfigType.LONG -> ((value as? Number)?.toLong() ?: (value as? String)?.toLongOrNull()) as T?
        ConfigType.FLOAT -> ((value as? Number)?.toFloat() ?: (value as? String)?.toFloatOrNull()) as T?
        ConfigType.DOUBLE -> ((value as? Number)?.toDouble() ?: (value as? String)?.toDoubleOrNull()) as T?
        ConfigType.BOOLEAN -> ((value as? Boolean) ?: (value as? String)?.toBoolean()) as T?
        ConfigType.STRING_SET -> ((value as? Collection<*>)?.map { it.toString() }?.toSet()) as T?
        else -> null
    }

    companion object {
        private val TOML_MAPPER = TomlMapper()
    }
}
