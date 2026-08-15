package com.lamprism.stoxio.network.defense

import java.net.URI

/**
 * Executes recovery HTTP requests pinned to one explicit channel id.
 *
 * @author RollW
 */
interface ChannelBoundHttpClient {

    fun get(
        channelId: String,
        uri: URI,
        headers: Map<String, String> = emptyMap(),
    ): ChannelBoundHttpResponse

    fun postForm(
        channelId: String,
        uri: URI,
        form: Map<String, String>,
        headers: Map<String, String> = emptyMap(),
    ): ChannelBoundHttpResponse
}
