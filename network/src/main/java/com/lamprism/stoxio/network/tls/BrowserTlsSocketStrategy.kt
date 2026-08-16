package com.lamprism.stoxio.network.tls

import java.io.IOException
import java.net.Socket
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import org.apache.hc.client5.http.ssl.TlsSocketStrategy
import org.apache.hc.core5.http.protocol.HttpContext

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

    override fun upgrade(
        socket: Socket,
        host: String,
        port: Int,
        attachment: Any?,
        context: HttpContext,
    ): SSLSocket {
        val client = ChromeTlsClient(host, profile, insecureTrust)
        val protocol = ChromeTlsClientProtocol(
            socket.getInputStream(),
            socket.getOutputStream(),
            profile.extensionOrder(),
        )
        protocol.connect(client)
        val session = BcTlsSSLSession(
            host,
            port,
            client.negotiatedProtocol()?.name ?: "TLSv1.2",
            profile.cipherSuiteName(client.negotiatedCipherSuite()),
            client.peerCertificates(),
        )
        if (!insecureTrust && !HttpsURLConnection.getDefaultHostnameVerifier().verify(host, session)) {
            throw IOException("Hostname verification failed for $host")
        }
        return BcTlsSSLSocket(socket, protocol, profile, session)
    }
}
