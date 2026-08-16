package com.lamprism.stoxio.network.http

import org.springframework.http.HttpMethod
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Verifies the request-level channel failover rules.
 *
 * @author RollW
 */
class ExternalChannelFailoverPolicyTest {

    private val policy = ExternalChannelFailoverPolicy()

    @Test
    fun `anti-bot statuses fail over for idempotent methods`() {
        assertTrue(policy.shouldFailover(HttpMethod.GET, 403))
        assertTrue(policy.shouldFailover(HttpMethod.HEAD, 429))
        assertTrue(policy.shouldFailover(HttpMethod.GET, 451))
        assertTrue(policy.shouldFailover(HttpMethod.GET, 418))
    }

    @Test
    fun `authentication status does not fail over`() {
        assertFalse(policy.shouldFailover(HttpMethod.GET, 401))
        assertFalse(policy.shouldFailover(HttpMethod.GET, 500))
    }

    @Test
    fun `non-idempotent methods never fail over`() {
        assertFalse(policy.shouldFailover(HttpMethod.POST, 403))
        assertFalse(policy.shouldFailover(HttpMethod.PUT, 429))
    }
}
