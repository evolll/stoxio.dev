package com.lamprism.stoxio.network.tls

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.bouncycastle.tls.NamedGroup

class ChromeTlsProfileTest {

    @Test
    fun `connection profile scopes grease values to the handshake`() {
        val profile = ChromeTlsProfile().forConnection()

        assertGreaseValue(profile.greaseCipherSuite())
        assertGreaseValue(profile.greaseGroup())
        assertGreaseValue(profile.greaseVersion())
        assertGreaseValue(profile.greaseSignatureAlgorithm())
        assertGreaseValue(profile.greaseExtension1())
        assertGreaseValue(profile.greaseExtension2())
        assertNotEquals(profile.greaseExtension1(), profile.greaseExtension2())
        assertEquals(profile.greaseCipherSuite(), profile.cipherSuites().first())
        assertEquals(profile.greaseGroup(), profile.supportedGroups().first())
        assertTrue(profile.postQuantumKeyAgreementEnabled())
        assertEquals(NamedGroup.X25519MLKEM768, profile.supportedGroups()[1])
        assertContentEquals(
            intArrayOf(NamedGroup.X25519MLKEM768, NamedGroup.x25519),
            profile.earlyKeyShareGroups(),
        )
        assertFalse(profile.greaseSignatureAlgorithmsEnabled())
    }

    @Test
    fun `classical profile omits the hybrid group`() {
        val profile = ChromeTlsProfile()
            .withoutPostQuantumKeyAgreement()
            .forConnection()

        assertFalse(profile.postQuantumKeyAgreementEnabled())
        assertContentEquals(
            intArrayOf(NamedGroup.x25519, NamedGroup.secp256r1, NamedGroup.secp384r1),
            profile.supportedGroups().copyOfRange(1, profile.supportedGroups().size),
        )
        assertContentEquals(intArrayOf(NamedGroup.x25519), profile.earlyKeyShareGroups())
    }

    @Test
    fun `signature algorithm grease is opt in`() {
        assertTrue(ChromeTlsProfile().withGreaseSignatureAlgorithms().greaseSignatureAlgorithmsEnabled())
    }

    private fun assertGreaseValue(value: Int) {
        val highByte = value ushr 8
        val lowByte = value and 0xFF
        assertEquals(highByte, lowByte)
        assertTrue((lowByte and 0x0F) == 0x0A)
    }
}
