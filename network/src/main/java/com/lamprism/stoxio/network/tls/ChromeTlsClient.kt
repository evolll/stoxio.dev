package com.lamprism.stoxio.network.tls

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Hashtable
import java.util.Vector
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import org.bouncycastle.math.ec.rfc7748.X25519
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
 * Certificate chain trust is checked here; hostname verification is finalized against the leaf
 * certificate after the handshake.
 *
 * @author RollW
 */
class ChromeTlsClient(
    private val host: String,
    private val profile: ChromeTlsProfile,
    private val insecureTrust: Boolean,
    private val tlsCrypto: BcTlsCrypto = BcTlsCrypto(SecureRandom()),
) : DefaultTlsClient(tlsCrypto) {

    private val trustManager = DEFAULT_TRUST_MANAGER
    private var selectedCipherSuite: Int = 0
    private var selectedProtocol: ProtocolVersion? = null
    private var peerCertificates: Array<X509Certificate> = emptyArray()
    private val echGreaseExtension = createEchGreaseExtension()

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
        TlsExtensionsUtils.addEmptyExtensionData(extensions, profile.greaseExtension1())
        extensions[profile.greaseExtension2()] = byteArrayOf(0)
        extensions[ChromeTlsProfile.ENCRYPTED_CLIENT_HELLO] = echGreaseExtension
        if (!isIpAddress(host)) {
            TlsExtensionsUtils.addServerNameExtensionClient(
                extensions,
                Vector<ServerName>().apply {
                    add(ServerName(NameType.host_name, host.toByteArray(Charsets.UTF_8)))
                },
            )
        }
        TlsExtensionsUtils.addEmptyExtensionData(extensions, ExtensionType.extended_master_secret)
        extensions[ExtensionType.renegotiation_info] = byteArrayOf(0)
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
                CERTIFICATE_FACTORIES.get().generateCertificate(ByteArrayInputStream(tlsCertificate.encoded))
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

    private fun createEchGreaseExtension(): ByteArray {
        val random = tlsCrypto.secureRandom
        val privateKey = ByteArray(ECH_PRIVATE_KEY_LENGTH)
        val encodedPublicKey = ByteArray(ECH_PUBLIC_KEY_LENGTH)
        try {
            X25519.generatePrivateKey(random, privateKey)
            X25519.generatePublicKey(privateKey, 0, encodedPublicKey, 0)
        } finally {
            privateKey.fill(0)
        }
        val payloadLength = ECH_MIN_PAYLOAD_LENGTH +
            random.nextInt(ECH_PAYLOAD_SIZE_VARIANTS) * ECH_PAYLOAD_SIZE_STEP +
            ECH_AEAD_TAG_LENGTH
        val payload = ByteArray(payloadLength)
        random.nextBytes(payload)

        return ByteArrayOutputStream(payloadLength + ECH_FIXED_BODY_LENGTH).apply {
            write(ECH_CLIENT_OUTER)
            writeUint16(ECH_HKDF_SHA256)
            writeUint16(ECH_AES_128_GCM)
            write(random.nextInt(256))
            writeUint16(encodedPublicKey.size)
            write(encodedPublicKey)
            writeUint16(payload.size)
            write(payload)
        }.toByteArray()
    }

    private fun ByteArrayOutputStream.writeUint16(value: Int) {
        write(value ushr 8)
        write(value)
    }

    private fun authenticationType(certificate: X509Certificate): String =
        if (certificate.publicKey.algorithm.equals("EC", ignoreCase = true)) {
            "ECDHE_ECDSA"
        } else {
            "ECDHE_RSA"
        }

    private fun isIpAddress(value: String): Boolean {
        if (value.indexOf(':') >= 0) {
            return true
        }
        val parts = value.split('.')
        if (parts.size != IPV4_PART_COUNT) {
            return false
        }
        return parts.all { part ->
            part.isNotEmpty() &&
                part.length <= IPV4_PART_MAX_LENGTH &&
                part.all { character -> character in '0'..'9' } &&
                part.toIntOrNull()?.let { number -> number <= IPV4_PART_MAX_VALUE } == true
        }
    }

    private companion object {
        private val DEFAULT_TRUST_MANAGER: X509TrustManager by lazy {
            val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            factory.init(null as KeyStore?)
            factory.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
                ?: error("No default X509 trust manager is available")
        }

        private val CERTIFICATE_FACTORIES: ThreadLocal<CertificateFactory> =
            ThreadLocal.withInitial { CertificateFactory.getInstance("X.509") }

        private const val IPV4_PART_COUNT = 4
        private const val IPV4_PART_MAX_LENGTH = 3
        private const val IPV4_PART_MAX_VALUE = 255
        private const val ECH_CLIENT_OUTER = 0
        private const val ECH_HKDF_SHA256 = 1
        private const val ECH_AES_128_GCM = 1
        private const val ECH_PUBLIC_KEY_LENGTH = 32
        private const val ECH_PRIVATE_KEY_LENGTH = 32
        private const val ECH_AEAD_TAG_LENGTH = 16
        private const val ECH_MIN_PAYLOAD_LENGTH = 128
        private const val ECH_PAYLOAD_SIZE_STEP = 32
        private const val ECH_PAYLOAD_SIZE_VARIANTS = 4
        private const val ECH_FIXED_BODY_LENGTH = 42
    }
}
