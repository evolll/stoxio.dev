package com.lamprism.stoxio.market.quote.collector.yahoo

/**
 * Maintains the Yahoo Finance crumb per outbound channel.
 *
 * @author RollW
 */
interface YahooCrumbProvider {

    fun crumb(channelId: String?): String?

    fun refresh(channelId: String): String?
}
