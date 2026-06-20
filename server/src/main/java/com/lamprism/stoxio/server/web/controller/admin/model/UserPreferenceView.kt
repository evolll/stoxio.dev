package com.lamprism.stoxio.server.web.controller.admin.model

/**
 * Admin projection of a user preference key-value pair.
 *
 * @author RollW
 */
data class UserPreferenceView(
    val key: String,
    val value: String,
)
