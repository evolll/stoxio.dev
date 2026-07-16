package com.lamprism.stoxio.server.state

import com.lamprism.stoxio.config.ConfigReader
import com.lamprism.stoxio.runtime.RuntimeStateStore
import java.nio.file.Path
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import tools.jackson.databind.ObjectMapper

/**
 * Provides the default file-backed runtime state store.
 *
 * @author RollW
 */
@Configuration
class RuntimeStateConfiguration {
    @Bean(destroyMethod = "close")
    fun runtimeStateStore(
        configReader: ConfigReader,
        objectMapper: ObjectMapper,
    ): RuntimeStateStore {
        val configuredPath = configReader[
            RuntimeStateConfigKeys.PATH,
            RuntimeStateConfigKeys.DEFAULT_PATH,
        ].ifBlank { RuntimeStateConfigKeys.DEFAULT_PATH }
        return FileRuntimeStateStore(Path.of(configuredPath), objectMapper)
    }
}
