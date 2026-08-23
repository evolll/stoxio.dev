package com.lamprism.stoxio.network.defense

/**
 * Manual recovery trigger for source defense strategies.
 *
 * @author RollW
 */
interface SourceUnblockRequester {

    /**
     * Requests a background unblock attempt for the source on the given channel.
     */
    fun requestUnblock(scope: String, sourceName: String, channelId: String): Boolean
}
