package com.lamprism.stoxio.market.collector.eastmoney.captcha

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.apache.hc.client5.http.cookie.BasicCookieStore
import org.apache.hc.client5.http.cookie.Cookie
import org.apache.hc.client5.http.cookie.CookieOrigin
import org.apache.hc.client5.http.impl.cookie.BasicClientCookie
import org.apache.hc.client5.http.impl.cookie.BasicDomainHandler

/**
 * Guards the EastMoney cookie identity, whose whole purpose is to make push2 requests carry the
 * visitor cookies the gate requires. The load-bearing detail is that a programmatically created
 * cookie is only sent to a subdomain when it declares [Cookie.DOMAIN_ATTR]; without it the domain
 * matcher falls back to exact-host matching and the cookie silently never leaves the client, which
 * looks identical to "the fix was never applied". These tests pin that behaviour down.
 *
 * @author RollW
 */
class EastMoneyCookieIdentityTest {

    private val push2Origin = CookieOrigin("push2.eastmoney.com", 443, "/api/qt/stock/get", true)
    private val domainHandler = BasicDomainHandler()

    @Test
    fun `seeds qgqp_b_id and exposes it as the browser id`() {
        val store = BasicCookieStore()
        val identity = EastMoneyCookieIdentity(store)

        identity.ensureInitialized()

        val qgqp = store.cookies.firstOrNull { it.name == "qgqp_b_id" }
        assertNotNull(qgqp, "qgqp_b_id must be seeded")
        assertEquals(qgqp.value, identity.browserId(), "browserId must equal the stored qgqp_b_id")
        assertEquals(32, qgqp.value.length, "qgqp_b_id must be a 32-char hex fingerprint")
    }

    @Test
    fun `browser id is stable across calls`() {
        val identity = EastMoneyCookieIdentity(BasicCookieStore())

        val first = identity.browserId()
        val second = identity.browserId()

        assertEquals(first, second, "the visitor identity must not drift within a process")
    }

    @Test
    fun `seeded cookies are sent to the push2 subdomain`() {
        val store = BasicCookieStore()
        EastMoneyCookieIdentity(store).ensureInitialized()

        for (cookie in store.cookies) {
            assertTrue(
                domainHandler.match(cookie, push2Origin),
                "cookie ${cookie.name} must match push2.eastmoney.com",
            )
        }
    }

    @Test
    fun `mark check user ok is sent to the push2 subdomain`() {
        val store = BasicCookieStore()
        val identity = EastMoneyCookieIdentity(store)
        identity.ensureInitialized()

        identity.markCheckUserOk()

        val flag = store.cookies.firstOrNull { it.name == "wsc_checkuser_ok" }
        assertNotNull(flag, "wsc_checkuser_ok must be written on a confirmed pass")
        assertEquals("1", flag.value)
        assertTrue(domainHandler.match(flag, push2Origin), "the unblock flag must reach push2")
    }

    @Test
    fun `a cookie without the domain attribute is NOT sent to the subdomain`() {
        // The control case that documents why DOMAIN_ATTR is mandatory: an otherwise identical cookie
        // that only sets the domain string (no DOMAIN_ATTR) fails to match the subdomain.
        val cookie = BasicClientCookie("qgqp_b_id", "deadbeef")
        cookie.domain = "eastmoney.com"
        cookie.path = "/"

        assertFalse(
            domainHandler.match(cookie, push2Origin),
            "without DOMAIN_ATTR the cookie must not match push2.eastmoney.com",
        )
    }
}
