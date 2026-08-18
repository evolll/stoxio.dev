package com.lamprism.stoxio.network.tls

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.bouncycastle.tls.ExtensionType

class ChromeTlsClientHelloEncodingTest {

    @Test
    fun `grease key share is prepended without changing the real share`() {
        val realShare = byteArrayOf(
            0,
            5,
            0,
            29,
            0,
            1,
            7,
        )

        val encoded = ChromeTlsClientProtocol.prependGreaseKeyShare(realShare, 0x4A4A)

        assertEquals(12, encoded.size)
        assertEquals(10, uint16(encoded, 0))
        assertEquals(0x4A4A, uint16(encoded, 2))
        assertEquals(1, uint16(encoded, 4))
        assertEquals(0, encoded[6].toInt())
        assertContentEquals(realShare.copyOfRange(2, realShare.size), encoded.copyOfRange(7, encoded.size))
    }

    @Test
    fun `client uses a nonempty secondary grease extension`() {
        val profile = ChromeTlsProfile().forConnection()
        val client = ChromeTlsClient("example.com", profile, true)
        val extensions = client.getClientExtensions()

        assertContentEquals(
            byteArrayOf(0),
            extensions[profile.greaseExtension2()] as ByteArray,
        )
        assertEquals(
            ExtensionType.key_share,
            profile.extensionOrder()[11],
        )
    }

    @Test
    fun `client emits a Chrome-shaped ECH grease body`() {
        val profile = ChromeTlsProfile().forConnection()
        val client = ChromeTlsClient("example.com", profile, true)
        val extension = client.getClientExtensions()[ChromeTlsProfile.ENCRYPTED_CLIENT_HELLO] as ByteArray
        val encodedKeyLength = uint16(extension, 6)
        val payloadLengthOffset = 8 + encodedKeyLength
        val payloadLength = uint16(extension, payloadLengthOffset)

        assertEquals(0, extension[0].toInt())
        assertEquals(1, uint16(extension, 1))
        assertEquals(1, uint16(extension, 3))
        assertEquals(32, encodedKeyLength)
        assertTrue(payloadLength in 144..240 && (payloadLength - 144) % 32 == 0)
        assertEquals(payloadLengthOffset + 2 + payloadLength, extension.size)
    }

    @Test
    fun `grease supported version is prepended to the version vector`() {
        val encoded = ChromeTlsClientProtocol.prependGreaseSupportedVersion(
            byteArrayOf(4, 3, 4, 3, 3),
            0x4A4A,
        )

        assertContentEquals(
            byteArrayOf(6, 0x4A, 0x4A, 3, 4, 3, 3),
            encoded,
        )
    }

    @Test
    fun `grease signature algorithm is prepended to the algorithm vector`() {
        val encoded = ChromeTlsClientProtocol.prependGreaseSignatureAlgorithm(
            byteArrayOf(0, 4, 4, 3, 8, 4),
            0x4A4A,
        )

        assertContentEquals(
            byteArrayOf(0, 6, 0x4A, 0x4A, 4, 3, 8, 4),
            encoded,
        )
    }

    @Test
    fun `wire-only ML-DSA schemes are prepended in Chrome order`() {
        val encoded = ChromeTlsClientProtocol.prependSignatureAlgorithms(
            byteArrayOf(0, 4, 4, 3, 8, 4),
            intArrayOf(0x0904, 0x0905, 0x0906),
        )

        assertContentEquals(
            byteArrayOf(0, 10, 9, 4, 9, 5, 9, 6, 4, 3, 8, 4),
            encoded,
        )
    }

    @Test
    fun `client hello padding follows the Chrome size thresholds`() {
        assertEquals(225, ChromeTlsClientProtocol.clientHelloPaddingLength(283))
        assertEquals(0, ChromeTlsClientProtocol.clientHelloPaddingLength(255))
        assertEquals(1, ChromeTlsClientProtocol.clientHelloPaddingLength(508))
        assertEquals(0, ChromeTlsClientProtocol.clientHelloPaddingLength(512))
    }

    @Test
    fun `client omits server name for an IP literal`() {
        val profile = ChromeTlsProfile().forConnection()
        val client = ChromeTlsClient("127.0.0.1", profile, true)

        assertFalse(client.getClientExtensions().containsKey(ExtensionType.server_name))
    }

    private fun uint16(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
}
