package com.lamprism.stoxio.network.tls

import java.io.IOException
import java.net.Socket
import java.security.SecureRandom
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import org.apache.hc.client5.http.ssl.DefaultHostnameVerifier
import org.apache.hc.client5.http.ssl.TlsSocketStrategy
import org.apache.hc.core5.http.protocol.HttpContext
import org.bouncycastle.tls.crypto.impl.bc.BcTlsCrypto

/**
 * HC5 classic TLS upgrade that layers a BouncyCastle Chrome-profile handshake over the already
 * connected or proxy-tunnelled socket.
 *
 * @author RollW
 */
class BrowserTlsSocketStrategy(
    private val profile: ChromeTlsProfile,
    private val insecureTrust: Boolean,
) : TlsSocketStrategy {

    private val tlsCrypto = BcTlsCrypto(SecureRandom())

    override fun upgrade(
        socket: Socket,
        host: String,
        port: Int,
        attachment: Any?,
        context: HttpContext,
    ): SSLSocket {
        val connectionProfile = profile.forConnection()
        val client = ChromeTlsClient(host, connectionProfile, insecureTrust, tlsCrypto)
        val protocol = ChromeTlsClientProtocol(
            socket.getInputStream(),
            socket.getOutputStream(),
            connectionProfile,
        )
        try {
            protocol.connect(client)
            val session = BcTlsSSLSession(
                host,
                port,
                client.negotiatedProtocol()?.name ?: "TLSv1.2",
                connectionProfile.cipherSuiteName(client.negotiatedCipherSuite()),
                client.peerCertificates(),
            )
            if (!insecureTrust) {
                verifyHostname(host, client)
            }
            return BcTlsSSLSocket(socket, protocol, connectionProfile, session)
        } catch (cause: IOException) {
            closeFailedHandshake(socket, protocol)
            throw cause
        } catch (cause: RuntimeException) {
            closeFailedHandshake(socket, protocol)
            throw cause
        }
    }

    private fun verifyHostname(host: String, client: ChromeTlsClient) {
        val peerCertificates = client.peerCertificates()
        if (peerCertificates.isEmpty()) {
            throw IOException("Hostname verification failed for $host: server did not provide a certificate")
        }
        try {
            HOSTNAME_VERIFIER.verify(host, peerCertificates[0])
        } catch (cause: SSLException) {
            throw IOException("Hostname verification failed for $host: ${cause.message}", cause)
        }
    }

    private fun closeFailedHandshake(socket: Socket, protocol: ChromeTlsClientProtocol) {
        runCatching { protocol.close() }
        runCatching { socket.close() }
    }

    private companion object {
        private val HOSTNAME_VERIFIER = DefaultHostnameVerifier()
    }
}
