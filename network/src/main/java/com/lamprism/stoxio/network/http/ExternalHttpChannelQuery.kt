package com.lamprism.stoxio.network.http

/**
 * Read boundary for configured outbound HTTP channels.
 *
 * @author RollW
 */
interface ExternalHttpChannelQuery {

    /**
     * Returns the channels currently available to the outbound channel selector.
     */
    fun listAll(): List<ExternalHttpChannelInfo>
}
