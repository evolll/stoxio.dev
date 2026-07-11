package com.lamprism.stoxio.network.http

/**
 * TLS configuration shared by every connection pool of one outbound channel.
 *
 * @author RollW
 */
class TlsProfile(
    cipherSuites: Array<String>,
) {

    private val configuredCipherSuites = cipherSuites.copyOf()

    fun cipherSuites(): Array<String> = configuredCipherSuites.copyOf()
}
