package com.lamprism.stoxio.market.upstream.eastmoney.captcha

import com.lamprism.stoxio.network.http.ExternalHttpChannelInitializer
import com.lamprism.stoxio.network.http.ExternalHttpChannelSpec
import com.lamprism.stoxio.network.http.ExternalHttpCookieStoreProvider
import jakarta.annotation.PostConstruct
import java.security.SecureRandom
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.apache.hc.client5.http.cookie.BasicCookieStore
import org.apache.hc.client5.http.cookie.Cookie
import org.apache.hc.client5.http.impl.cookie.BasicClientCookie
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Holds EastMoney visitor identities and writes them into channel-specific [BasicCookieStore]
 * instances so every outbound channel carries its own browser-like cookies.
 *
 * EastMoney's push2 quote gate rejects requests that lack the visitor cookies a browser would carry
 * (`qgqp_b_id`, the `st_*` fingerprints, and the post-captcha `wsc_checkuser_ok` flag). A browser sets
 * these from page JavaScript via `document.cookie`; no upstream response ever sends a `Set-Cookie`
 * header. The bare HTTP client therefore never acquires them on its own, so this component seeds them
 * directly. The same `qgqp_b_id` is reused as the captcha `browserid`, so the identity that clears the
 * IP block (via the captcha flow) is the identity push2 is later recognised under.
 *
 * Identity is channel-scoped and not persisted: `qgqp_b_id` is a client-generated random fingerprint
 * the server does not validate against history, so a fresh one per process and channel is sufficient.
 * If the IP is still blocked after a restart, the captcha unblock path re-clears it.
 *
 * @author RollW
 */
@Component
class EastMoneyCookieIdentity(
    private val cookieStoreProvider: ExternalHttpCookieStoreProvider,
) : ExternalHttpChannelInitializer {

    private val random = SecureRandom()
    private val identities = ConcurrentHashMap<String, ChannelIdentity>()

    /**
     * Seeds the direct visitor fingerprint at startup so direct-mode requests are ready immediately.
     */
    @PostConstruct
    fun seedOnStartup() {
        ensureInitialized(ExternalHttpChannelSpec.DIRECT_ID)
    }

    /**
     * Generates and stores the visitor fingerprint cookies exactly once. Safe to call from multiple
     * threads: the first caller wins the CAS and seeds; the rest return immediately.
     */
    fun ensureInitialized() {
        ensureInitialized(ExternalHttpChannelSpec.DIRECT_ID)
    }

    override fun initialize(channelId: String) {
        ensureInitialized(channelId)
    }

    /**
     * Generates and stores the visitor fingerprint cookies for [channelId] exactly once.
     */
    fun ensureInitialized(channelId: String) {
        identity(channelId).ensureInitialized(channelId)
    }

    /**
     * The captcha `browserid`, equal to the stored `qgqp_b_id`. Initializes the identity on first use
     * so a captcha attempt triggered before startup seeding still gets a consistent value.
     */
    fun browserId(channelId: String): String {
        ensureInitialized(channelId)
        return identity(channelId).browserId.get()
    }

    /**
     * Records a confirmed captcha pass by writing `wsc_checkuser_ok=1`, the flag a browser's captcha
     * widget sets on success. The bare HTTP client cannot run that JavaScript, so it is written here
     * after the `/api/valid` step clears the IP.
     */
    fun markCheckUserOk(channelId: String) {
        identity(channelId).putCookie(channelId, COOKIE_WSC_CHECKUSER_OK, "1")
        logger.info("Marked EastMoney captcha cleared for channel {} (wsc_checkuser_ok=1)", channelId)
    }

    /**
     * Returns the cookie store bound to [channelId]. The caller owns the channel's HTTP client, while
     * this component owns the visitor identity stored in that client's cookie jar.
     */
    fun cookieStore(channelId: String): BasicCookieStore {
        return cookieStoreProvider.cookieStore(channelId)
    }

    private fun identity(channelId: String): ChannelIdentity {
        return identities.computeIfAbsent(channelId) { ChannelIdentity() }
    }

    private fun randomHex(bytes: Int): String {
        val buffer = ByteArray(bytes)
        random.nextBytes(buffer)
        val builder = StringBuilder(bytes * 2)
        for (b in buffer) {
            builder.append(HEX_DIGITS[(b.toInt() ushr 4) and 0xF])
            builder.append(HEX_DIGITS[b.toInt() and 0xF])
        }
        return builder.toString()
    }

    private fun randomDigits(length: Int): String {
        val builder = StringBuilder(length)
        // Lead with 1-9 so the value reads like a real numeric id of the intended width.
        builder.append('1' + random.nextInt(9))
        for (i in 1 until length) {
            builder.append('0' + random.nextInt(10))
        }
        return builder.toString()
    }

    private fun randomAlphanumeric(length: Int): String {
        val builder = StringBuilder(length)
        for (i in 0 until length) {
            builder.append(ALPHANUMERIC[random.nextInt(ALPHANUMERIC.length)])
        }
        return builder.toString()
    }

    private inner class ChannelIdentity {
        val initialized = AtomicBoolean(false)
        val browserId = AtomicReference<String>("")

        fun ensureInitialized(channelId: String) {
            if (!initialized.compareAndSet(false, true)) {
                return
            }
            val qgqp = randomHex(QGQP_HEX_BYTES)
            browserId.set(qgqp)
            putCookie(channelId, COOKIE_QGQP_B_ID, qgqp)
            putCookie(channelId, COOKIE_ST_PVI, randomDigits(ST_PVI_DIGITS))
            putCookie(channelId, COOKIE_ST_SI, randomDigits(ST_SI_DIGITS))
            putCookie(channelId, COOKIE_ST_NVI, randomAlphanumeric(ST_NVI_LENGTH))
            logger.info("Seeded EastMoney visitor identity for channel {} (qgqp_b_id={})", channelId, qgqp)
        }

        /**
         * Adds a cookie scoped to the whole `eastmoney.com` family. The [Cookie.DOMAIN_ATTR] attribute
         * is mandatory, not redundant with [BasicClientCookie.setDomain]: Apache HttpClient's domain
         * matcher only performs subdomain matching when that attribute is present, and otherwise
         * requires an exact host match. Without it a cookie set for `eastmoney.com` would never be sent
         * to `push2.eastmoney.com`.
         */
        fun putCookie(channelId: String, name: String, value: String) {
            val cookie = BasicClientCookie(name, value)
            cookie.domain = COOKIE_DOMAIN
            cookie.setAttribute(Cookie.DOMAIN_ATTR, COOKIE_DOMAIN)
            cookie.path = "/"
            cookie.setAttribute(Cookie.PATH_ATTR, "/")
            // A null expiry keeps the cookie session-scoped; setting creationDate avoids it being
            // treated as already expired. Called explicitly because the Instant overload is ambiguous
            // with the Date-typed property accessor in Kotlin.
            cookie.setCreationDate(Instant.now())
            cookieStore(channelId).addCookie(cookie)
        }
    }

    companion object {
        private val logger = LoggerFactory.getLogger(EastMoneyCookieIdentity::class.java)

        private const val COOKIE_DOMAIN = "eastmoney.com"

        private const val COOKIE_QGQP_B_ID = "qgqp_b_id"
        private const val COOKIE_ST_PVI = "st_pvi"
        private const val COOKIE_ST_SI = "st_si"
        private const val COOKIE_ST_NVI = "st_nvi"
        private const val COOKIE_WSC_CHECKUSER_OK = "wsc_checkuser_ok"

        // Cookie value shapes mirror the real browser values captured from EastMoney.
        private const val QGQP_HEX_BYTES = 16
        private const val ST_PVI_DIGITS = 14
        private const val ST_SI_DIGITS = 14
        private const val ST_NVI_LENGTH = 25

        private const val HEX_DIGITS = "0123456789abcdef"
        private const val ALPHANUMERIC =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    }
}
