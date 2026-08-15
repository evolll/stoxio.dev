package com.lamprism.stoxio.network.defense

import java.net.URI

/**
 * Executes recovery HTTP requests pinned to one explicit channel id.
 *
 * @author RollW
 */
interface ChannelBoundHttpClient {

    /**
     * Performs a GET strictly on [channelId]; the request never fails over to another channel.
     */
    fun get(
        channelId: String,
        uri: URI,
        headers: Map<String, String> = emptyMap(),
    ): ChannelBoundHttpResponse

    /**
     * Performs a form-encoded POST strictly on [channelId]; the request never fails over to another
     * channel.
     */
    fun postForm(
        channelId: String,
        uri: URI,
        form: Map<String, String>,
        headers: Map<String, String> = emptyMap(),
    ): ChannelBoundHttpResponse
}
