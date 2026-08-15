package com.lamprism.stoxio.network.health

/**
 * Admin query boundary for source health state.
 *
 * @author RollW
 */
interface SourceHealthQuery {

    fun listAll(): List<SourceHealthEntry>

    fun status(scope: String, name: String, channelId: String?): SourceHealthStatus?

    fun reset(scope: String, name: String, channelId: String?)
}
