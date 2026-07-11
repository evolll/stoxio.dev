package com.lamprism.stoxio.network.http

import java.util.Collections
import javax.net.ssl.SSLContext
import org.springframework.stereotype.Component

/**
 * Creates a SearXNG-style TLS cipher-suite ordering for an outbound channel.
 *
 * @author RollW
 */
@Component
class TlsProfileFactoryImpl : TlsProfileFactory {

    override fun create(): TlsProfile {
        val cipherSuites = SSLContext.getDefault().defaultSSLParameters.cipherSuites.toMutableList()
        val stablePrefixSize = cipherSuites.size.coerceAtMost(STABLE_PREFIX_SIZE)
        val stablePrefix = cipherSuites.subList(0, stablePrefixSize).toList()
        val shuffledSuffix = cipherSuites.subList(stablePrefixSize, cipherSuites.size).toMutableList()
        Collections.shuffle(shuffledSuffix)
        return TlsProfile((stablePrefix + shuffledSuffix).toTypedArray())
    }

    private companion object {
        private const val STABLE_PREFIX_SIZE = 3
    }
}
