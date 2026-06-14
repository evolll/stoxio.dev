package com.lamprism.stoxio.server.config

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * @author RollW
 */
@Configuration
class JacksonConfiguration {

    @Bean
    fun kotlinModuleCustomizer(): JsonMapperBuilderCustomizer =
        JsonMapperBuilderCustomizer { builder ->
            builder.findAndAddModules()
        }
}
