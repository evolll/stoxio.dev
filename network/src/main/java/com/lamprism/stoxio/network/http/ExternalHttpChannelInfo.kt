package com.lamprism.stoxio.network.http

/**
 * Read-only description of one configured outbound HTTP channel.
 *
 * Credentials are represented only by their presence. Their values never cross this boundary.
 *
 * @author RollW
 */
data class ExternalHttpChannelInfo(
    val id: String,
    val direct: Boolean,
    val scheme: String?,
    val host: String?,
    val port: Int?,
    val hasCredentials: Boolean,
)
