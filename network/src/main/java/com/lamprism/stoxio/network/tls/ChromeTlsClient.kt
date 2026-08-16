package com.lamprism.stoxio.network.tls

import java.io.ByteArrayInputStream
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Hashtable
import java.util.Vector
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import org.bouncycastle.tls.CertificateStatusRequest
import org.bouncycastle.tls.CertificateStatusType
import org.bouncycastle.tls.DefaultTlsClient
import org.bouncycastle.tls.ExtensionType
import org.bouncycastle.tls.NameType
import org.bouncycastle.tls.OCSPStatusRequest
import org.bouncycastle.tls.ProtocolName
import org.bouncycastle.tls.ProtocolVersion
import org.bouncycastle.tls.ServerName
import org.bouncycastle.tls.ServerOnlyTlsAuthentication
import org.bouncycastle.tls.SignatureAndHashAlgorithm
import org.bouncycastle.tls.SignatureScheme
import org.bouncycastle.tls.TlsAuthentication
import org.bouncycastle.tls.TlsExtensionsUtils
import org.bouncycastle.tls.TlsServerCertificate
import org.bouncycastle.tls.crypto.impl.bc.BcTlsCrypto

/**
 * BouncyCastle TLS 1.2/1.3 client that emits a Chrome-like ClientHello.
 *
 * Certificate chain trust is checked here; hostname verification is finalized by the socket session
 * after the handshake so the platform verifier sees a normal peer certificate chain.
 *
 * @author RollW
 */
class ChromeTlsClient(
    private val host: String,
    private val profile: ChromeTlsProfile,
    private val insecureTrust: Boolean,
) : DefaultTlsClient(BcTlsCrypto(SecureRandom())) {

    private val certificateFactory = CertificateFactory.getInstance("X.509")
    private val trustManager = defaultTrustManager()
    private var selectedCipherSuite: Int = 0
    private var selectedProtocol: ProtocolVersion? = null
    private var peerCertificates: Array<X509Certificate> = emptyArray()

    fun peerCertificates(): Array<X509Certificate> = peerCertificates.copyOf()

    fun negotiatedProtocol(): ProtocolVersion? = selectedProtocol

    fun negotiatedCipherSuite(): Int = selectedCipherSuite

    override fun getProtocolVersions(): Array<ProtocolVersion> = profile.protocolVersions()

    override fun getCipherSuites(): IntArray = profile.cipherSuites()

    override fun getEarlyKeyShareGroups(): Vector<Int> {
        val groups = Vector<Int>()
        for (group in profile.earlyKeyShareGroups()) {
            groups.add(group)
        }
        return groups
    }

    override fun getClientExtensions(): Hashtable<*, *> {
        val extensions = Hashtable<Int, ByteArray>()
        for (grease in profile.greaseValues()) {
            TlsExtensionsUtils.addEmptyExtensionData(extensions, grease)
        }
        TlsExtensionsUtils.addServerNameExtensionClient(
            extensions,
            Vector<ServerName>().apply {
                add(ServerName(NameType.host_name, host.toByteArray(Charsets.UTF_8)))
            },
        )
        TlsExtensionsUtils.addEmptyExtensionData(extensions, ExtensionType.extended_master_secret)
        TlsExtensionsUtils.addEmptyExtensionData(extensions, ExtensionType.renegotiation_info)
        TlsExtensionsUtils.addSupportedGroupsExtension(extensions, profile.supportedGroups())
        TlsExtensionsUtils.addSupportedPointFormatsExtension(extensions, profile.pointFormats())
        TlsExtensionsUtils.addEmptyExtensionData(extensions, ExtensionType.session_ticket)
        TlsExtensionsUtils.addALPNExtensionClient(
            extensions,
            Vector<ProtocolName>().apply { add(ProtocolName.HTTP_1_1) },
        )
        TlsExtensionsUtils.addStatusRequestExtension(
            extensions,
            CertificateStatusRequest(CertificateStatusType.ocsp, OCSPStatusRequest(null, null)),
        )
        TlsExtensionsUtils.addSignatureAlgorithmsExtension(extensions, signatureAlgorithms())
        TlsExtensionsUtils.addEmptyExtensionData(extensions, ExtensionType.signed_certificate_timestamp)
        TlsExtensionsUtils.addPSKKeyExchangeModesExtension(extensions, profile.pskKeyExchangeModes())
        TlsExtensionsUtils.addPaddingExtension(extensions, 0)
        return extensions
    }

    override fun notifyServerVersion(serverVersion: ProtocolVersion) {
        selectedProtocol = serverVersion
    }

    override fun notifySelectedCipherSuite(selectedCipherSuite: Int) {
        this.selectedCipherSuite = selectedCipherSuite
    }

    override fun getAuthentication(): TlsAuthentication = object : ServerOnlyTlsAuthentication() {
        override fun notifyServerCertificate(serverCertificate: TlsServerCertificate) {
            peerCertificates = serverCertificate.certificate.certificateList.map { tlsCertificate ->
                certificateFactory.generateCertificate(ByteArrayInputStream(tlsCertificate.encoded))
                    as X509Certificate
            }.toTypedArray()
            if (!insecureTrust) {
                trustManager.checkServerTrusted(peerCertificates, authenticationType(peerCertificates[0]))
            }
        }
    }

    private fun signatureAlgorithms(): Vector<SignatureAndHashAlgorithm> {
        val algorithms = Vector<SignatureAndHashAlgorithm>()
        for (scheme in profile.signatureSchemes()) {
            algorithms.add(SignatureScheme.getSignatureAndHashAlgorithm(scheme))
        }
        return algorithms
    }

    private fun authenticationType(certificate: X509Certificate): String =
        if (certificate.publicKey.algorithm.equals("EC", ignoreCase = true)) {
            "ECDHE_ECDSA"
        } else {
            "ECDHE_RSA"
        }

    private fun defaultTrustManager(): X509TrustManager {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as java.security.KeyStore?)
        return factory.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
            ?: error("No default X509 trust manager is available")
    }
}
