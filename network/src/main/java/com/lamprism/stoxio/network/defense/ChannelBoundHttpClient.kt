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

    /**
     * Performs a GET strictly on [channelId] and returns only status and headers without reading the
     * response body, so recovery warmups do not download or retain a full page.
     */
    fun getStatus(
        channelId: String,
        uri: URI,
        headers: Map<String, String> = emptyMap(),
    ): ChannelBoundHttpStatus
}
