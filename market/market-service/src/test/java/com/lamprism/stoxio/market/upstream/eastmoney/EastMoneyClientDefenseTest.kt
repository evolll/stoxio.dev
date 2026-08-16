package com.lamprism.stoxio.market.upstream.eastmoney

import com.lamprism.stoxio.network.defense.DefenseStep
import com.lamprism.stoxio.network.defense.ExecuteTransportStep
import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.defense.SourceDefensePlanRegistry
import com.lamprism.stoxio.network.defense.StatusClassificationStep
import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.http.OutboundHttpClient
import com.lamprism.stoxio.network.http.OutboundHttpRequest
import com.lamprism.stoxio.network.http.OutboundHttpResponse
import org.springframework.http.HttpHeaders
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Verifies that the EastMoney push2 client consumes the unified defense chain instead of building
 * RestClient requests itself.
 *
 * @author RollW
 */
class EastMoneyClientDefenseTest {

    @Test
    fun `returns the chain response body and channel`() {
        val transport = RecordingTransport(
            statusCode = 200,
            body = """{"data":{"f43":12.34}}""",
            channelId = "proxy-a",
        )
        val client = EastMoneyClient(chainOf(transport))

        val response = client.getQuote("1.600519", "f43", null)

        assertEquals("""{"data":{"f43":12.34}}""", String(response.body))
        assertEquals("proxy-a", response.channelId)
        assertTrue(transport.request.uri.query.contains("secid=1.600519"))
    }

    @Test
    fun `maps a classified defense failure to a source-aware exception`() {
        val transport = RecordingTransport(
            statusCode = 429,
            body = "",
            channelId = "proxy-a",
        )
        val client = EastMoneyClient(chainOf(transport))

        val failure = assertFailsWith<EastMoneyHttpException> {
            client.getQuote("1.600519", "f43", null)
        }

        assertEquals(SourceFailureKind.RATE_LIMITED, failure.failureKind)
        assertEquals("proxy-a", failure.channelId)
    }

    private fun chainOf(transport: OutboundHttpClient): SourceDefenseChain {
        val steps = listOf(
            ExecuteTransportStep(transport),
            StatusClassificationStep(),
        )
        return SourceDefenseChain(SourceDefensePlanRegistry(emptyList(), steps))
    }

    private class RecordingTransport(
        private val statusCode: Int,
        private val body: String,
        private val channelId: String,
    ) : OutboundHttpClient {

        lateinit var request: OutboundHttpRequest

        override fun execute(request: OutboundHttpRequest): OutboundHttpResponse {
            this.request = request
            return OutboundHttpResponse(
                statusCode = statusCode,
                headers = HttpHeaders(),
                body = body.toByteArray(),
                channelId = channelId,
            )
        }
    }
}
