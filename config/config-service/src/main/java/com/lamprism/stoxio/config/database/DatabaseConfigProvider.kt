package com.lamprism.stoxio.config.database

import com.lamprism.stoxio.config.ConfigPath
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.config.ConfigReader
import com.lamprism.stoxio.config.ConfigSource
import com.lamprism.stoxio.config.ConfigSpecification
import com.lamprism.stoxio.config.ConfigSpecificationHelper.deserialize
import com.lamprism.stoxio.config.ConfigSpecificationHelper.serialize
import com.lamprism.stoxio.config.ConfigSpecificationProvider
import com.lamprism.stoxio.config.ConfigType
import com.lamprism.stoxio.config.ConfigValue
import com.lamprism.stoxio.config.SnapshotConfigValue
import org.springframework.stereotype.Component

/**
 * Reads and writes configuration values from the system_config database table.
 * Implements [ConfigProvider] backed by JPA persistence.
 *
 * @author RollW
 */
@Component
class DatabaseConfigProvider(
    private val repository: SystemConfigRepository,
    private val specificationProvider: ConfigSpecificationProvider,
) : ConfigProvider {
    override val metadata: ConfigReader.Metadata = ConfigReader.Metadata(
        name = "DatabaseConfigProvider",
        paths = listOf(ConfigPath("database", ConfigSource.DATABASE))
    )

    override fun get(key: String): String? {
        return repository.find(key)?.value
    }

    override fun get(key: String, defaultValue: String?): String? {
        return repository.find(key)?.value ?: defaultValue
    }

    override fun <T, V> get(specification: ConfigSpecification<T, V>): T? {
        val raw = repository.find(specification.key.name)?.value ?: return null
        return raw.deserialize(specification)
    }

    override fun <T, V> get(specification: ConfigSpecification<T, V>, defaultValue: T): T {
        return get(specification) ?: defaultValue
    }

    override fun <T, V> getValue(specification: ConfigSpecification<T, V>): ConfigValue<T, V> =
        SnapshotConfigValue(get(specification), ConfigSource.DATABASE, specification)

    override fun list(specifications: List<ConfigSpecification<*, *>>): List<ConfigValue<*, *>> {
        return specifications.map { getValue(it) }
    }

    override fun set(key: String, value: String?): ConfigSource {
        if (!supports(key)) {
            return ConfigSource.NONE
        }
        if (value == null) {
            repository.delete(key)
        } else {
            repository.upsert(key, value)
        }
        return ConfigSource.DATABASE
    }

    override fun <T, V> set(spec: ConfigSpecification<T, V>, value: T?): ConfigSource {
        if (!supports(spec.key.name)) {
            return ConfigSource.NONE
        }
        if (value == null) {
            repository.delete(spec.key.name)
        } else {
            repository.upsert(spec.key.name, value.serialize(spec) ?: return ConfigSource.NONE)
        }
        return ConfigSource.DATABASE
    }

    override fun <T, V> reset(spec: ConfigSpecification<T, V>): ConfigSource {
        if (!supports(spec.key.name)) {
            return ConfigSource.NONE
        }
        return if (repository.delete(spec.key.name)) ConfigSource.DATABASE else ConfigSource.NONE
    }

    override fun supports(key: String): Boolean {
        val spec = specificationProvider.getSpecification(key) ?: return false
        return ConfigSource.DATABASE in spec.supportedSources
    }

    private fun <T> serialize(value: T): String = when (value) {
        is Set<*> -> value.joinToString(",")
        else -> value.toString()
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T, V> deserialize(raw: String, spec: ConfigSpecification<T, V>): T? = when (spec.key.type) {
        ConfigType.STRING -> raw as T
        ConfigType.INT -> raw.toIntOrNull() as T?
        ConfigType.LONG -> raw.toLongOrNull() as T?
        ConfigType.FLOAT -> raw.toFloatOrNull() as T?
        ConfigType.DOUBLE -> raw.toDoubleOrNull() as T?
        ConfigType.BOOLEAN -> raw.toBoolean() as T?
        ConfigType.STRING_SET -> raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet() as T?
        else -> null
    }
}
