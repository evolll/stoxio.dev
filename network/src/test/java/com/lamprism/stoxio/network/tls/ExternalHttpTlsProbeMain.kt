package com.lamprism.stoxio.network.tls

import com.lamprism.stoxio.network.http.ExternalHttpProxyEndpoint
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.cert.X509Certificate
import javax.net.ssl.SSLSocket
import org.apache.hc.client5.http.auth.AuthScope
import org.apache.hc.client5.http.classic.methods.HttpGet
import org.apache.hc.client5.http.config.RequestConfig
import org.apache.hc.client5.http.impl.auth.BasicCredentialsProvider
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient
import org.apache.hc.client5.http.impl.classic.HttpClients
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder
import org.apache.hc.client5.http.io.HttpClientConnectionManager
import org.apache.hc.client5.http.ssl.TlsSocketStrategy
import org.apache.hc.core5.http.io.HttpClientResponseHandler
import org.apache.hc.core5.http.io.SocketConfig
import org.apache.hc.core5.http.protocol.HttpContext
import org.apache.hc.core5.util.Timeout

/**
 * Runs one outbound request through the production Chrome-profile TLS strategy.
 *
 * The first argument is the target URL. The optional second argument is a proxy endpoint in the
 * same format as the `http.egress.proxies` configuration.
 *
 * @author RollW
 */
class ExternalHttpTlsProbeMain {

    companion object {

        @JvmStatic
        fun main(args: Array<String>) {
            val target = args.getOrNull(0) ?: DEFAULT_TARGET
            val proxy = parseProxy(args.getOrNull(1))
            val insecureTrust = System.getProperty(INSECURE_PROPERTY)?.toBoolean() == true
            val connectionManager = buildConnectionManager(proxy, insecureTrust)
            val client = buildHttpClient(connectionManager, proxy)
            try {
                println("target=$target")
                println("channel=${proxy?.id ?: "direct"}")
                println("trust=${if (insecureTrust) "insecure" else "verified"}")
                execute(client, target)
            } finally {
                client.close()
                connectionManager.close()
            }
        }

        private fun execute(client: CloseableHttpClient, target: String) {
            try {
                client.execute(HttpGet(target), HttpClientResponseHandler { response ->
                    val body = response.entity?.content?.use { stream ->
                        String(stream.readNBytes(MAX_BODY_BYTES), StandardCharsets.UTF_8)
                    }.orEmpty()
                    println("status=${response.code}")
                    println("body=${body.replace('\n', ' ').replace('\r', ' ').trim()}")
                    Unit
                })
            } catch (cause: Exception) {
                printCauseChain(cause)
                throw cause
            }
        }

        private fun buildConnectionManager(
            proxy: ExternalHttpProxyEndpoint?,
            insecureTrust: Boolean,
        ) =
            PoolingHttpClientConnectionManagerBuilder.create()
                .setTlsSocketStrategy(ProbeTlsSocketStrategy(insecureTrust))
                .apply {
                    if (proxy?.isSocks == true) {
                        setDefaultSocketConfig(
                            SocketConfig.custom()
                                .setSocksProxyAddress(proxy.socksAddress)
                                .build(),
                        )
                    }
                }
                .build()

        private fun buildHttpClient(
            connectionManager: HttpClientConnectionManager,
            proxy: ExternalHttpProxyEndpoint?,
        ) = HttpClients.custom()
            .disableAutomaticRetries()
            .setConnectionManager(connectionManager)
            .apply {
                if (proxy != null && !proxy.isSocks) {
                    setProxy(proxy.httpHost)
                }
                if (proxy?.hasCredentials == true) {
                    val credentialsProvider = BasicCredentialsProvider()
                    credentialsProvider.setCredentials(
                        AuthScope(proxy.hostName, proxy.port),
                        proxy.credentials,
                    )
                    setDefaultCredentialsProvider(credentialsProvider)
                }
            }
            .setDefaultRequestConfig(
                RequestConfig.custom()
                    .setConnectionRequestTimeout(Timeout.ofSeconds(10))
                    .setResponseTimeout(Timeout.ofSeconds(30))
                    .build(),
            )
            .build()

        private fun parseProxy(value: String?): ExternalHttpProxyEndpoint? {
            if (value.isNullOrBlank()) {
                return null
            }
            return ExternalHttpProxyEndpoint.parse(value)
                ?: throw IllegalArgumentException("Invalid proxy endpoint")
        }

        private fun printCauseChain(cause: Throwable) {
            var current: Throwable? = cause
            while (current != null) {
                System.err.println("${current.javaClass.name}: ${current.message}")
                current = current.cause
            }
        }

        private const val DEFAULT_TARGET = "https://example.com/"
        private const val MAX_BODY_BYTES = 512
        private const val INSECURE_PROPERTY = "tlsProbeInsecure"
    }

    private class ProbeTlsSocketStrategy(insecureTrust: Boolean) : TlsSocketStrategy {

        private val delegate = BrowserTlsSocketStrategy(ChromeTlsProfile(), insecureTrust)

        override fun upgrade(
            socket: Socket,
            host: String,
            port: Int,
            attachment: Any?,
            context: HttpContext,
        ): SSLSocket {
            val upgradedSocket = delegate.upgrade(socket, host, port, attachment, context)
            val session = upgradedSocket.session
            val certificateChain = runCatching {
                session.peerCertificates.filterIsInstance<X509Certificate>()
            }.getOrDefault(emptyList())
            val certificate = certificateChain.firstOrNull()
            println("tls.protocol=${session.protocol}")
            println("tls.cipherSuite=${session.cipherSuite}")
            println("tls.peerSubject=${certificate?.subjectX500Principal?.name ?: "unavailable"}")
            println("tls.peerCertificateCount=${certificateChain.size}")
            certificateChain.forEachIndexed { index, peerCertificate ->
                println("tls.peerCertificate[$index].subject=${peerCertificate.subjectX500Principal.name}")
                println("tls.peerCertificate[$index].issuer=${peerCertificate.issuerX500Principal.name}")
            }
            return upgradedSocket
        }
    }
}
