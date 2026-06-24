package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.config.ConfigSpecification
import com.lamprism.stoxio.config.ConfigSpecification.Companion.keyName
import com.lamprism.stoxio.config.ConfigSpecificationProvider
import com.lamprism.stoxio.config.ConfigType
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.ConfigItemView
import com.lamprism.stoxio.server.web.controller.admin.model.SetConfigRequest
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import tech.rollw.common.web.CommonErrorCode

/**
 * Admin endpoints for inspecting and overriding the self-built configuration system. Lists every
 * declared specification with its effective value and source, writes an override, or resets one
 * back to its default. Secret values are never returned.
 *
 * @author RollW
 */
@AdminApi
class AdminConfigController(
    private val configProvider: ConfigProvider,
    private val specificationProvider: ConfigSpecificationProvider,
) {

    /**
     * Lists every configuration item with its metadata and effective value.
     */
    @GetMapping("/config")
    fun list(): HttpResponse<List<ConfigItemView>> {
        val items = specificationProvider.specifications.map { spec ->
            ConfigItemView.from(spec, configProvider.getValue(spec))
        }
        return HttpResponse.success(items)
    }

    /**
     * Sets an override for the item identified by [key], parsing the supplied string to the item's
     * declared type before storing it.
     */
    @PutMapping("/config/{key}")
    fun set(
        @PathVariable key: String,
        @Valid @RequestBody request: SetConfigRequest,
    ): HttpResponse<Unit> {
        val spec = requireSpecification(key)
        store(spec, request.value)
        return HttpResponse.success(null)
    }

    /**
     * Removes any override for the item identified by [key] so its default applies again.
     */
    @DeleteMapping("/config/{key}")
    fun reset(@PathVariable key: String): HttpResponse<Unit> {
        val spec = requireSpecification(key)
        configProvider.reset(spec)
        return HttpResponse.success(null)
    }

    /**
     * Looks up the specification for [key], raising a not-found error rather than letting a null
     * surface as an opaque failure.
     */
    private fun requireSpecification(key: String): AttributedConfigSpecification<*, *> =
        specificationProvider.getSpecification(key)
            ?: throw StoxioException(CommonErrorCode.ERROR_NOT_FOUND, "Unknown config key: $key")

    /**
     * Parses [raw] to the type the specification declares and stores it.
     */
    @Suppress("UNCHECKED_CAST")
    private fun store(spec: ConfigSpecification<*, *>, raw: String) {
        val parsed: Any = parse(spec, raw)
        configProvider.set(spec as ConfigSpecification<Any, Any>, parsed)
    }

    /**
     * Converts the string payload into the value type the specification declares, raising a
     * bad-request error when the payload does not parse.
     */
    private fun parse(spec: ConfigSpecification<*, *>, raw: String): Any =
        try {
            when (spec.key.type) {
                ConfigType.STRING -> raw
                ConfigType.INT -> raw.trim().toInt()
                ConfigType.LONG -> raw.trim().toLong()
                ConfigType.FLOAT -> raw.trim().toFloat()
                ConfigType.DOUBLE -> raw.trim().toDouble()
                ConfigType.BOOLEAN -> raw.trim().toBooleanStrict()
                ConfigType.STRING_SET -> raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                else -> raw
            }
        } catch (cause: IllegalArgumentException) {
            throw StoxioException(
                CommonErrorCode.ERROR_ILLEGAL_ARGUMENT,
                "Invalid value for ${spec.keyName}: $raw",
                cause
            )
        }
}
