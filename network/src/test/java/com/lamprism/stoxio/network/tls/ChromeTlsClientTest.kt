package com.lamprism.stoxio.network.tls

import org.bouncycastle.tls.ExtensionType
import kotlin.test.Test
import kotlin.test.assertContentEquals

class ChromeTlsClientTest {

    @Test
    fun `renegotiation info extension contains an empty renegotiated connection`() {
        val client = ChromeTlsClient("example.com", ChromeTlsProfile(), true)
        val extensions = client.getClientExtensions()
        val renegotiationInfo = extensions[ExtensionType.renegotiation_info] as ByteArray

        assertContentEquals(
            byteArrayOf(0),
            renegotiationInfo,
        )
    }
}
