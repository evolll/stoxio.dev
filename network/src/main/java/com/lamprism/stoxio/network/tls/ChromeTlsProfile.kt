package com.lamprism.stoxio.network.tls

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
 * All arrays are ordered exactly as offered on the wire so the emitted ClientHello stays coherent.
 * The profile intentionally offers TLS 1.3 first and ALPN http/1.1 only, matching the transport
 * decision to avoid an HTTP/2 SETTINGS fingerprint.
 *
 * @author RollW
 */
class ChromeTlsProfile {

    fun protocolVersions(): Array<ProtocolVersion> =
        PROTOCOL_VERSIONS.copyOf()

    fun cipherSuites(): IntArray =
        CIPHER_SUITES.copyOf()

    fun supportedGroups(): IntArray =
        SUPPORTED_GROUPS.copyOf()

    fun earlyKeyShareGroups(): IntArray =
        EARLY_KEY_SHARE_GROUPS.copyOf()

    fun signatureSchemes(): IntArray =
        SIGNATURE_SCHEMES.copyOf()

    fun extensionOrder(): IntArray =
        EXTENSION_ORDER.copyOf()

    fun greaseValue(): Int = GREASE

    fun greaseValues(): IntArray =
        intArrayOf(GREASE, GREASE_SECONDARY)

    fun pointFormats(): ShortArray =
        POINT_FORMATS.copyOf()

    fun pskKeyExchangeModes(): ShortArray =
        PSK_KEY_EXCHANGE_MODES.copyOf()

    fun cipherSuiteNames(): Array<String> =
        CIPHER_SUITE_NAMES.copyOf()

    fun cipherSuiteName(cipherSuite: Int): String {
        val index = CIPHER_SUITES.indexOfFirst { candidate -> candidate == cipherSuite }
        return CIPHER_SUITE_NAMES.getOrElse(index) { "TLS_UNKNOWN" }
    }

    companion object {
        const val GREASE = 0x0A0A
        const val GREASE_SECONDARY = 0x2A2A

        private val PROTOCOL_VERSIONS = arrayOf(
            ProtocolVersion.TLSv13,
            ProtocolVersion.TLSv12,
        )

        /**
         * Chrome 120 family order: AES GCM TLS 1.3 first, then ECDHE GCM/CBC TLS 1.2, then the RSA
         * fallbacks a real Chrome binary still offers.
         */
        private val CIPHER_SUITES = intArrayOf(
            GREASE,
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

        private val SUPPORTED_GROUPS = intArrayOf(
            GREASE,
            NamedGroup.x25519,
            NamedGroup.secp256r1,
            NamedGroup.secp384r1,
        )

        private val EARLY_KEY_SHARE_GROUPS = intArrayOf(
            NamedGroup.x25519,
            NamedGroup.secp256r1,
        )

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

        /**
         * Chrome 120 family extension sequence. Zero-length extensions are still written in this
         * order by the custom protocol writer.
         */
        private val EXTENSION_ORDER = intArrayOf(
            GREASE,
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
            ExtensionType.psk_key_exchange_modes,
            ExtensionType.key_share,
            ExtensionType.supported_versions,
            GREASE_SECONDARY,
            ExtensionType.padding,
        )

        private val POINT_FORMATS = shortArrayOf(
            ECPointFormat.uncompressed,
        )

        private val PSK_KEY_EXCHANGE_MODES = shortArrayOf(
            PskKeyExchangeMode.psk_dhe_ke,
        )
    }
}
