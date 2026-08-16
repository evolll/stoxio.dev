package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.http.OutboundHttpClient
import com.lamprism.stoxio.network.http.OutboundHttpRequest
import com.lamprism.stoxio.network.http.OutboundHttpResponse
import java.net.URI
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.Executor
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Verifies the request-path defense chain lifecycle and the failed-channel pinning rule.
 *
 * @author RollW
 */
class SourceDefenseChainTest {

    @Test
    fun `request lifecycle returns the transport response`() {
        val transport = FakeOutboundHttpClient(
            statusCode = 200,
            body = "quote payload",
            channelId = "proxy-a",
        )
        val chain = chainOf(
            ExecuteTransportStep(transport),
            StatusClassificationStep(),
        )

        val outcome = chain.execute(
            OutboundHttpRequest(
                uri = URI.create("https://push2.eastmoney.com/api/qt/stock/get"),
                method = HttpMethod.GET,
            ),
        )

        val succeeded = assertIs<DefenseSucceeded>(outcome)
        assertEquals(200, succeeded.response.statusCode)
        assertEquals("quote payload", String(succeeded.response.body))
        assertEquals("proxy-a", succeeded.channelId)
    }

    @Test
    fun `strict request pins the initial channel even when a preferred channel is present`() {
        val transport = FakeOutboundHttpClient(
            statusCode = 200,
            body = "pinned payload",
            channelId = "proxy-a",
        )
        val chain = chainOf(
            ExecuteTransportStep(transport),
            StatusClassificationStep(),
        )

        val outcome = chain.execute(
            OutboundHttpRequest(
                uri = URI.create("https://i.eastmoney.com/websitecaptcha/api/checkuser"),
                method = HttpMethod.GET,
                preferredChannelId = "proxy-b",
                strictChannelId = "proxy-a",
            ),
        )

        val succeeded = assertIs<DefenseSucceeded>(outcome)
        assertEquals("proxy-a", succeeded.channelId)
        assertEquals("proxy-a", transport.requests.single().preferredChannelId)
        assertEquals("proxy-a", transport.requests.single().strictChannelId)
    }

    @Test
    fun `non-success status is classified with retry-after`() {
        val context = DefenseContext("push2.eastmoney.com", "proxy-a")
        context.attachRequest(request())
        context.setResponse(
            DefenseResponse(
                statusCode = 429,
                headers = HttpHeaders().apply { set(HttpHeaders.RETRY_AFTER, "120") },
                body = ByteArray(0),
            ),
        )
        val step = StatusClassificationStep()

        assertEquals(DefenseStepResult.CONTINUE, step.execute(context))
        assertEquals(SourceFailureKind.RATE_LIMITED, context.failureKind)
        assertEquals(120, context.retryAfter?.seconds)
        assertEquals("proxy-a", context.failedChannelId)
    }

    @Test
    fun `success status marks the run succeeded and continues`() {
        val context = DefenseContext("push2.eastmoney.com", "proxy-a")
        context.attachRequest(request())
        context.setResponse(DefenseResponse(200, HttpHeaders(), ByteArray(0)))

        assertEquals(DefenseStepResult.CONTINUE, StatusClassificationStep().execute(context))
        assertTrue(context.succeeded)
    }

    @Test
    fun `execute transport stores the raw response and actual channel`() {
        val context = DefenseContext("push2.eastmoney.com", "proxy-a")
        context.attachRequest(request())
        val transport = FakeOutboundHttpClient(200, "raw body", "proxy-b")

        assertEquals(DefenseStepResult.CONTINUE, ExecuteTransportStep(transport).execute(context))
        assertEquals(200, context.statusCode)
        assertEquals("raw body", context.body)
        assertEquals("proxy-b", context.channelId)
        assertTrue(context.isChannelAttempted("proxy-b"))
    }

    @Test
    fun `dedicated defense runs on the first failed channel only`() {
        val defense = RecordingSiteDefense()
        val step = DedicatedSiteDefenseStep(
            siteDefenseRegistry = SiteDefenseRegistry(listOf(defense)),
            executor = Executor { runnable -> runnable.run() },
            clock = Clock.fixed(Instant.parse("2026-08-15T12:00:00Z"), ZoneOffset.UTC),
        )
        val context = DefenseContext("push2.eastmoney.com", "proxy-a")
        context.markFailure(SourceFailureKind.CAPTCHA)
        context.rotateTo("proxy-b")

        assertEquals(DefenseStepResult.COMPLETED, step.execute(context))

        assertTrue(context.deferred)
        assertEquals("proxy-a", defense.preflightChannelId)
        assertEquals("proxy-a", defense.unblockChannelId)
    }

    private fun chainOf(vararg steps: DefenseStep): SourceDefenseChain =
        SourceDefenseChainImpl(steps.toList())

    private fun request(): OutboundHttpRequest =
        OutboundHttpRequest(
            uri = URI.create("https://push2.eastmoney.com/api/qt/stock/get"),
            method = HttpMethod.GET,
        )

    private class FakeOutboundHttpClient(
        private val statusCode: Int,
        private val body: String,
        private val channelId: String,
    ) : OutboundHttpClient {

        val requests = mutableListOf<OutboundHttpRequest>()

        override fun execute(request: OutboundHttpRequest): OutboundHttpResponse {
            requests += request
            return OutboundHttpResponse(
                statusCode = statusCode,
                headers = HttpHeaders(),
                body = body.toByteArray(),
                channelId = channelId,
            )
        }
    }

    private class RecordingStep(
        val name: String,
        private val stepOrder: Int,
    ) : DefenseStep {

        override fun execute(context: DefenseContext): DefenseStepResult =
            DefenseStepResult.CONTINUE

        override fun order(): Int = stepOrder
    }

    private class RecordingSiteDefense : SiteDefense {

        var preflightChannelId: String? = null
        var unblockChannelId: String? = null

        override fun supports(host: String): Boolean = true

        override fun preflight(channelId: String, host: String): SiteDefensePreflightResult {
            preflightChannelId = channelId
            return SiteDefensePreflightResult.BLOCKED
        }

        override fun unblock(channelId: String, host: String): SiteDefenseUnblockResult {
            unblockChannelId = channelId
            return SiteDefenseUnblockResult.PASSED
        }
    }
}
