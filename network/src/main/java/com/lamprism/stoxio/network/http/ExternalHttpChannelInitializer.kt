package com.lamprism.stoxio.network.http

/**
 * Extension point for channel-scoped state that must exist before a channel sends requests.
 *
 * @author RollW
 */
interface ExternalHttpChannelInitializer {

    fun initialize(channelId: String)
}
