package com.lamprism.stoxio.network.profile

/**
 * Selects a browser request profile for one outbound destination.
 *
 * @author RollW
 */
interface BrowserRequestProfileResolver {

    fun resolve(host: String?): BrowserRequestProfile
}
