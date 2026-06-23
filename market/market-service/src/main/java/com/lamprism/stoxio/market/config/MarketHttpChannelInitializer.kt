package com.lamprism.stoxio.market.config

/**
 * Extension point for channel-scoped state that must exist before a channel sends requests.
 *
 * @author RollW
 */
interface MarketHttpChannelInitializer {

    fun initialize(channelId: String)
}
