package com.lamprism.stoxio.market.collector.eastmoney.captcha

import jakarta.annotation.PostConstruct
import java.security.SecureRandom
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.apache.hc.client5.http.cookie.BasicCookieStore
import org.apache.hc.client5.http.cookie.Cookie
import org.apache.hc.client5.http.impl.cookie.BasicClientCookie
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Holds this process's EastMoney visitor identity and writes it into the shared [BasicCookieStore]
 * so every EastMoney request carries the same browser-like cookies.
 *
 * EastMoney's push2 quote gate rejects requests that lack the visitor cookies a browser would carry
 * (`qgqp_b_id`, the `st_*` fingerprints, and the post-captcha `wsc_checkuser_ok` flag). A browser sets
 * these from page JavaScript via `document.cookie`; no upstream response ever sends a `Set-Cookie`
 * header. The bare HTTP client therefore never acquires them on its own, so this component seeds them
 * directly. The same `qgqp_b_id` is reused as the captcha `browserid`, so the identity that clears the
 * IP block (via the captcha flow) is the identity push2 is later recognised under.
 *
 * Identity is process-scoped and not persisted: `qgqp_b_id` is a client-generated random fingerprint
 * the server does not validate against history, so a fresh one per process is sufficient. If the IP is
 * still blocked after a restart, the captcha unblock path re-clears it.
 *
 * @author RollW
 */
@Component
class EastMoneyCookieIdentity(
    private val cookieStore: BasicCookieStore,
) {

    private val random = SecureRandom()
    private val initialized = AtomicBoolean(false)
    private val browserId = AtomicReference<String>("")

    /**
     * Seeds the visitor fingerprint cookies at startup so the first push2 request already carries them.
     */
    @PostConstruct
    fun seedOnStartup() {
        ensureInitialized()
    }

    /**
     * Generates and stores the visitor fingerprint cookies exactly once. Safe to call from multiple
     * threads: the first caller wins the CAS and seeds; the rest return immediately.
     */
    fun ensureInitialized() {
        if (!initialized.compareAndSet(false, true)) {
            return
        }
        val qgqp = randomHex(QGQP_HEX_BYTES)
        browserId.set(qgqp)
        putCookie(COOKIE_QGQP_B_ID, qgqp)
        putCookie(COOKIE_ST_PVI, randomDigits(ST_PVI_DIGITS))
        putCookie(COOKIE_ST_SI, randomDigits(ST_SI_DIGITS))
        putCookie(COOKIE_ST_NVI, randomAlphanumeric(ST_NVI_LENGTH))
        logger.info("Seeded EastMoney visitor identity (qgqp_b_id={})", qgqp)
    }

    /**
     * The captcha `browserid`, equal to the stored `qgqp_b_id`. Initializes the identity on first use
     * so a captcha attempt triggered before startup seeding still gets a consistent value.
     */
    fun browserId(): String {
        ensureInitialized()
        return browserId.get()
    }

    /**
     * Records a confirmed captcha pass by writing `wsc_checkuser_ok=1`, the flag a browser's captcha
     * widget sets on success. The bare HTTP client cannot run that JavaScript, so it is written here
     * after the `/api/valid` step clears the IP.
     */
    fun markCheckUserOk() {
        putCookie(COOKIE_WSC_CHECKUSER_OK, "1")
        logger.info("Marked EastMoney captcha cleared (wsc_checkuser_ok=1)")
    }

    /**
     * Adds a cookie scoped to the whole `eastmoney.com` family. The [Cookie.DOMAIN_ATTR] attribute is
     * mandatory, not redundant with [BasicClientCookie.setDomain]: Apache HttpClient's domain matcher
     * only performs subdomain matching when that attribute is present, and otherwise requires an exact
     * host match. Without it a cookie set for `eastmoney.com` would never be sent to `push2.eastmoney.com`.
     */
    private fun putCookie(name: String, value: String) {
        val cookie = BasicClientCookie(name, value)
        cookie.domain = COOKIE_DOMAIN
        cookie.setAttribute(Cookie.DOMAIN_ATTR, COOKIE_DOMAIN)
        cookie.path = "/"
        cookie.setAttribute(Cookie.PATH_ATTR, "/")
        // A null expiry keeps the cookie session-scoped; setting creationDate avoids it being treated
        // as already expired (which addCookie would drop rather than store). Called explicitly because
        // the Instant overload is ambiguous with the Date-typed property accessor in Kotlin.
        cookie.setCreationDate(Instant.now())
        cookieStore.addCookie(cookie)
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
