package com.lamprism.stoxio.server.web.controller.admin.model

import jakarta.validation.constraints.NotNull

/**
 * Request to set a configuration value. The value arrives as a string and is parsed to the
 * specification's declared type on the server before it is stored.
 *
 * @author RollW
 */
data class SetConfigRequest(
    @field:NotNull
    val value: String,
)
