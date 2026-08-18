package com.lamprism.stoxio.network.tls

import java.util.concurrent.ThreadLocalRandom
import org.bouncycastle.tls.CipherSuite
import org.bouncycastle.tls.ECPointFormat
import org.bouncycastle.tls.ExtensionType
import org.bouncycastle.tls.NamedGroup
import org.bouncycastle.tls.ProtocolVersion
import org.bouncycastle.tls.PskKeyExchangeMode
import org.bouncycastle.tls.SignatureScheme

/**
 * Immutable Chrome-like TLS handshake profile.
 *
 * A base profile is cheap to share. Callers create a connection profile for each handshake so
 * GREASE values and the extension permutation are not repeated across connections. The default
 * profile follows the Chrome 151 desktop wire profile and offers the X25519-ML-KEM-768 hybrid
 * group. Newer experimental wire features can be enabled explicitly.
 *
 * @author RollW
 */
class ChromeTlsProfile private constructor(
    private val grease: GreaseValues,
    private val postQuantumKeyAgreement: Boolean,
    private val greaseSignatureAlgorithms: Boolean,
) {

    constructor() : this(GreaseValues.default(), true, false)

    private val protocolVersions = arrayOf(
        ProtocolVersion.TLSv13,
        ProtocolVersion.TLSv12,
    )

    private val cipherSuites = intArrayOf(
        grease.cipherSuite,
        CipherSuite.TLS_AES_128_GCM_SHA256,
        CipherSuite.TLS_AES_256_GCM_SHA384,
        CipherSuite.TLS_CHACHA20_POLY1305_SHA256,
        CipherSuite.TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256,
        CipherSuite.TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256,
        CipherSuite.TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384,
        CipherSuite.TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384,
        CipherSuite.TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256,
        CipherSuite.TLS_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256,
        CipherSuite.TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA,
        CipherSuite.TLS_ECDHE_RSA_WITH_AES_256_CBC_SHA,
        CipherSuite.TLS_RSA_WITH_AES_128_GCM_SHA256,
        CipherSuite.TLS_RSA_WITH_AES_256_GCM_SHA384,
        CipherSuite.TLS_RSA_WITH_AES_128_CBC_SHA,
        CipherSuite.TLS_RSA_WITH_AES_256_CBC_SHA,
    )

    private val supportedGroups = if (postQuantumKeyAgreement) {
        intArrayOf(
            grease.group,
            NamedGroup.X25519MLKEM768,
            NamedGroup.x25519,
            NamedGroup.secp256r1,
            NamedGroup.secp384r1,
        )
    } else {
        intArrayOf(
            grease.group,
            NamedGroup.x25519,
            NamedGroup.secp256r1,
            NamedGroup.secp384r1,
        )
    }

    private val earlyKeyShareGroups = if (postQuantumKeyAgreement) {
        intArrayOf(NamedGroup.X25519MLKEM768, NamedGroup.x25519)
    } else {
        intArrayOf(NamedGroup.x25519)
    }

    private val extensionOrder = intArrayOf(
        grease.extension1,
        ExtensionType.server_name,
        ExtensionType.extended_master_secret,
        ExtensionType.renegotiation_info,
        ExtensionType.supported_groups,
        ExtensionType.ec_point_formats,
        ExtensionType.session_ticket,
        ExtensionType.application_layer_protocol_negotiation,
        ExtensionType.status_request,
        ExtensionType.signature_algorithms,
        ExtensionType.signed_certificate_timestamp,
        ExtensionType.key_share,
        ExtensionType.psk_key_exchange_modes,
        ExtensionType.supported_versions,
        ExtensionType.cookie,
        ENCRYPTED_CLIENT_HELLO,
        grease.extension2,
    )

    /**
     * Returns a profile with values scoped to one TLS connection.
     */
    fun forConnection(): ChromeTlsProfile =
        ChromeTlsProfile(GreaseValues.random(), postQuantumKeyAgreement, greaseSignatureAlgorithms)

    /**
     * Returns a profile that uses the classical Chrome group set for legacy endpoints.
     */
    fun withoutPostQuantumKeyAgreement(): ChromeTlsProfile =
        ChromeTlsProfile(grease, false, greaseSignatureAlgorithms)

    /**
     * Returns a profile with the newer BoringSSL signature-algorithm GREASE experiment enabled.
     */
    fun withGreaseSignatureAlgorithms(): ChromeTlsProfile =
        ChromeTlsProfile(grease, postQuantumKeyAgreement, true)

    /**
     * Returns whether the profile offers the Chrome X25519-ML-KEM-768 hybrid group.
     */
    fun postQuantumKeyAgreementEnabled(): Boolean = postQuantumKeyAgreement

    fun greaseSignatureAlgorithmsEnabled(): Boolean = greaseSignatureAlgorithms

    fun protocolVersions(): Array<ProtocolVersion> = protocolVersions.copyOf()

    fun cipherSuites(): IntArray = cipherSuites.copyOf()

    fun supportedGroups(): IntArray = supportedGroups.copyOf()

    fun earlyKeyShareGroups(): IntArray = earlyKeyShareGroups.copyOf()

    fun signatureSchemes(): IntArray = SIGNATURE_SCHEMES.copyOf()

    /**
     * Returns signature schemes advertised on the wire but not used by BC's certificate verifier.
     */
    fun wireOnlySignatureSchemes(): IntArray = WIRE_ONLY_SIGNATURE_SCHEMES.copyOf()

    fun extensionOrder(): IntArray = extensionOrder.copyOf()

    fun greaseValue(): Int = grease.cipherSuite

    fun greaseValues(): IntArray = intArrayOf(grease.extension1, grease.extension2)

    fun greaseCipherSuite(): Int = grease.cipherSuite

    fun greaseGroup(): Int = grease.group

    fun greaseVersion(): Int = grease.version

    fun greaseSignatureAlgorithm(): Int = grease.signatureAlgorithm

    fun greaseExtension1(): Int = grease.extension1

    fun greaseExtension2(): Int = grease.extension2

    fun pointFormats(): ShortArray = POINT_FORMATS.copyOf()

    fun pskKeyExchangeModes(): ShortArray = PSK_KEY_EXCHANGE_MODES.copyOf()

    fun cipherSuiteNames(): Array<String> = CIPHER_SUITE_NAMES.copyOf()

    fun cipherSuiteName(cipherSuite: Int): String {
        val index = this.cipherSuites.indexOfFirst { candidate -> candidate == cipherSuite }
        return CIPHER_SUITE_NAMES.getOrElse(index) { "TLS_UNKNOWN" }
    }

    private class GreaseValues(
        val cipherSuite: Int,
        val group: Int,
        val version: Int,
        val extension1: Int,
        val extension2: Int,
        val signatureAlgorithm: Int,
    ) {

        companion object {

            fun default(): GreaseValues = GreaseValues(
                GREASE,
                GREASE,
                GREASE,
                GREASE,
                GREASE_SECONDARY,
                GREASE,
            )

            fun random(): GreaseValues {
                val random = ThreadLocalRandom.current()
                val extension1 = create(random)
                var extension2 = create(random)
                while (extension2 == extension1) {
                    extension2 = create(random)
                }
                return GreaseValues(
                    create(random),
                    create(random),
                    create(random),
                    extension1,
                    extension2,
                    create(random),
                )
            }

            private fun create(random: ThreadLocalRandom): Int {
                val octet = (random.nextInt(GREASE_SLOT_COUNT) shl 4) or GREASE_NIBBLE
                return (octet shl 8) or octet
            }

            private const val GREASE_NIBBLE = 0x0A
            private const val GREASE_SLOT_COUNT = 16
        }
    }

    companion object {

        const val GREASE = 0x0A0A
        const val GREASE_SECONDARY = 0x2A2A
        const val ENCRYPTED_CLIENT_HELLO = 0xFE0D

        private val SIGNATURE_SCHEMES = intArrayOf(
            SignatureScheme.ecdsa_secp256r1_sha256,
            SignatureScheme.rsa_pss_rsae_sha256,
            SignatureScheme.rsa_pkcs1_sha256,
            SignatureScheme.ecdsa_secp384r1_sha384,
            SignatureScheme.rsa_pss_rsae_sha384,
            SignatureScheme.rsa_pkcs1_sha384,
            SignatureScheme.rsa_pss_rsae_sha512,
            SignatureScheme.rsa_pkcs1_sha512,
        )

        private val WIRE_ONLY_SIGNATURE_SCHEMES = intArrayOf(
            SignatureScheme.DRAFT_mldsa44,
            SignatureScheme.DRAFT_mldsa65,
            SignatureScheme.DRAFT_mldsa87,
        )

        private val CIPHER_SUITE_NAMES = arrayOf(
            "GREASE",
            "TLS_AES_128_GCM_SHA256",
            "TLS_AES_256_GCM_SHA384",
            "TLS_CHACHA20_POLY1305_SHA256",
            "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256",
            "TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256",
            "TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384",
            "TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384",
            "TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256",
            "TLS_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256",
            "TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA",
            "TLS_ECDHE_RSA_WITH_AES_256_CBC_SHA",
            "TLS_RSA_WITH_AES_128_GCM_SHA256",
            "TLS_RSA_WITH_AES_256_GCM_SHA384",
            "TLS_RSA_WITH_AES_128_CBC_SHA",
            "TLS_RSA_WITH_AES_256_CBC_SHA",
        )

        private val POINT_FORMATS = shortArrayOf(
            ECPointFormat.uncompressed,
        )

        private val PSK_KEY_EXCHANGE_MODES = shortArrayOf(
            PskKeyExchangeMode.psk_dhe_ke,
        )
    }
}
