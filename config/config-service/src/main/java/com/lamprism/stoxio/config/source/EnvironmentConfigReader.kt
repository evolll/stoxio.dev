package com.lamprism.stoxio.config.source

import com.lamprism.stoxio.config.ConfigPath
import com.lamprism.stoxio.config.ConfigReader
import com.lamprism.stoxio.config.ConfigSource
import com.lamprism.stoxio.config.ConfigSpecification
import com.lamprism.stoxio.config.ConfigType
import com.lamprism.stoxio.config.ConfigValue
import com.lamprism.stoxio.config.SnapshotConfigValue

/**
 * Reads configuration values from environment variables.
 * Maps config keys to environment variable names by converting dots and hyphens to underscores and uppercasing.
 *
 * @author RollW
 */
class EnvironmentConfigReader(
    private val env: (String) -> String? = System::getenv,
) : ConfigReader {
    override val metadata: ConfigReader.Metadata = ConfigReader.Metadata(
        name = "EnvironmentConfigReader",
        paths = listOf(ConfigPath("Environment", ConfigSource.ENVIRONMENT))
    )

    override fun get(key: String): String? {
        return env(key.toEnvKey())
    }

    override fun get(key: String, defaultValue: String?): String? {
        return env(key.toEnvKey()) ?: defaultValue
    }

    override fun <T, V> get(specification: ConfigSpecification<T, V>): T? {
        val raw = env(specification.key.name.toEnvKey()) ?: return null
        return convert(raw, specification)
    }

    override fun <T, V> get(specification: ConfigSpecification<T, V>, defaultValue: T): T {
        return get(specification) ?: defaultValue
    }

    override fun <T, V> getValue(specification: ConfigSpecification<T, V>): ConfigValue<T, V> =
        SnapshotConfigValue(get(specification), ConfigSource.ENVIRONMENT, specification)

    override fun list(specifications: List<ConfigSpecification<*, *>>): List<ConfigValue<*, *>> {
        return specifications.map { getValue(it) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T, V> convert(raw: String, spec: ConfigSpecification<T, V>): T? = when (spec.key.type) {
        ConfigType.STRING -> raw as T
        ConfigType.INT -> raw.toIntOrNull() as T?
        ConfigType.LONG -> raw.toLongOrNull() as T?
        ConfigType.FLOAT -> raw.toFloatOrNull() as T?
        ConfigType.DOUBLE -> raw.toDoubleOrNull() as T?
        ConfigType.BOOLEAN -> raw.toBoolean() as T?
        ConfigType.STRING_SET -> raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet() as T?
        else -> null
    }

    private fun String.toEnvKey(): String = replace('.', '_').replace('-', '_').uppercase()
}
