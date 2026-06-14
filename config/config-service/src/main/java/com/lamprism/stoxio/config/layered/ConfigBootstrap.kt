package com.lamprism.stoxio.config.layered

import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.config.ConfigReader
import com.lamprism.stoxio.config.ConfigSpecificationProvider
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import com.lamprism.stoxio.config.database.DatabaseConfigProvider
import com.lamprism.stoxio.config.source.EnvironmentConfigReader
import com.lamprism.stoxio.config.source.TomlConfigReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary

/**
 * Spring configuration class that bootstraps the configuration system.
 * Collects all [ConfigSpecificationSupplier] beans and wires the [CombinedConfigProvider].
 *
 * @author RollW
 */
@Configuration
class ConfigBootstrap {
    @Bean
    fun configSpecificationProvider(
        suppliers: List<ConfigSpecificationSupplier>,
    ): ConfigSpecificationProvider = SuppliedConfigSpecificationProvider(suppliers)

    @Bean
    @Primary
    fun configProvider(
        databaseConfigProvider: DatabaseConfigProvider,
    ): ConfigProvider {
        val readers = buildList {
            loadTomlReader()?.let { add(it) }
            add(EnvironmentConfigReader())
            add(databaseConfigProvider)
        }
        return CombinedConfigProvider(readers = readers, writers = listOf(databaseConfigProvider))
    }

    private fun loadTomlReader(): ConfigReader? {
        val stream = resolveTomlStream() ?: return null
        return runCatching { TomlConfigReader(stream) }.getOrNull()
    }

    private fun resolveTomlStream(): InputStream? {
        System.getenv(CONFIG_FILE_ENV)?.let { path ->
            File(path).takeIf { it.isFile }?.let { return FileInputStream(it) }
        }
        File(DEFAULT_CONFIG_FILE).takeIf { it.isFile }?.let { return FileInputStream(it) }
        File("stoxio.toml").takeIf { it.isFile }?.let { return FileInputStream(it) }
        return ConfigBootstrap::class.java.getResourceAsStream("/stoxio.toml")
    }

    companion object {
        private const val CONFIG_FILE_ENV = "STOXIO_CONFIG_FILE"
        private const val DEFAULT_CONFIG_FILE = "conf/stoxio.toml"
    }
}
