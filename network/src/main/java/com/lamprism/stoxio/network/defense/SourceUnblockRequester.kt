package com.lamprism.stoxio.network.defense

/**
 * Admin query boundary for manual source defense operations.
 *
 * @author RollW
 */
interface SourceUnblockRequester {

    fun requestUnblock(sourceName: String, channelId: String): Boolean
}
