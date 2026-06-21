package com.lamprism.stoxio.config.layered

import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.config.ConfigReader
import com.lamprism.stoxio.config.ConfigSpecificationProvider
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import com.lamprism.stoxio.config.database.DatabaseConfigProvider
import com.lamprism.stoxio.config.event.EventProxyConfigProvider
import com.lamprism.stoxio.config.source.EnvironmentConfigReader
import com.lamprism.stoxio.config.source.TomlConfigReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.ApplicationEventPublisher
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
class ConfigConfiguration {
    @Bean
    fun configSpecificationProvider(
        suppliers: List<ConfigSpecificationSupplier>,
    ): ConfigSpecificationProvider = SuppliedConfigSpecificationProvider(suppliers)

    @Bean
    @Primary
    fun configProvider(
        @Qualifier("localConfigProvider") localConfigReader: ConfigProvider,
        databaseConfigProvider: DatabaseConfigProvider,
        configSpecificationProvider: ConfigSpecificationProvider,
        applicationEventPublisher: ApplicationEventPublisher,
    ): ConfigProvider {
        val readers = buildList {
            add(localConfigReader)
            add(EnvironmentConfigReader())
            add(databaseConfigProvider)
        }
        return EventProxyConfigProvider(
            CombinedConfigProvider(
                readers = readers,
                writers = listOf(databaseConfigProvider)
            ),
            configSpecificationProvider,
            applicationEventPublisher
        )
    }
}
