package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigSource
import com.lamprism.stoxio.config.ConfigSpecification.Companion.keyName
import com.lamprism.stoxio.config.ConfigValue

/**
 * Admin view of one configuration item: its key, metadata and the effective value with the source
 * it resolved from. Secret items never carry their value; it is masked so an API key is never
 * exposed over the wire.
 *
 * @author RollW
 */
data class ConfigItemView(
    val key: String,
    val description: String,
    val type: String,
    val value: String?,
    val source: ConfigSource,
    val secret: Boolean,
    val supportedSources: List<ConfigSource>,
) {
    companion object {

        private const val MASKED = "***"

        /**
         * Builds a view from a specification and its resolved value. The value is rendered to a
         * string for transport and masked outright when the item is secret.
         */
        @JvmStatic
        fun from(
            specification: AttributedConfigSpecification<*, *>,
            resolved: ConfigValue<*, *>,
        ): ConfigItemView = ConfigItemView(
            key = specification.keyName,
            description = specification.description.value,
            type = specification.key.type.toString(),
            value = if (specification.secret) MASKED else resolved.value?.toString(),
            source = resolved.source,
            secret = specification.secret,
            supportedSources = specification.supportedSources,
        )
    }
}
