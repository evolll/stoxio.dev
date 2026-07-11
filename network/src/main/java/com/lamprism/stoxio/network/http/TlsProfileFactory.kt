package com.lamprism.stoxio.network.http

/**
 * Creates the TLS configuration assigned to one outbound channel.
 *
 * @author RollW
 */
interface TlsProfileFactory {

    fun create(): TlsProfile
}
