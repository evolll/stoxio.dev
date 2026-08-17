package com.lamprism.stoxio.market.upstream.eastmoney.captcha

import java.util.concurrent.ThreadLocalRandom
import javax.imageio.ImageIO
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Drives EastMoney's "Titan" slider captcha end to end in pure Java so that a blocked source IP can
 * be cleared without a browser or JS engine.
 *
 * Flow (all endpoints are plain HTTP/JSONP, no DOM needed):
 *  1. checkuser reports whether this IP is blocked.
 *  2. getContextId issues a context id.
 *  3. get is called once for the fresh context and returns the slide challenge with its three image
 *     references (the current widget no longer serves an init challenge first).
 *  4. fullbg and bg are downloaded and reassembled by [CaptchaImageDescrambler].
 *  5. [GapDetector] finds the notch and converts it to the slider travel distance.
 *  6. [TrajectoryBuilder] synthesizes a human-like drag track.
 *  7. The plaintext (`type=slide|u=<distance>|d=<track>|...`) is XXTEA-encrypted by [XxteaCipher]
 *     and posted to Titan `Validate`.
 *  8. On Titan `Validate` RC:0, its `Data.Result` (a JSON *string* carrying the `validate` token) is
 *     parsed and that token is posted to the site `/api/valid` endpoint — THIS is the step that
 *     actually clears the IP. The IP is cleared only when `/api/valid` returns `ReturnCode:0` with
 *     `Data.ValidtyCode:1`, after which push2 quote calls recover on their own (per-IP, no cookie
 *     needed — confirmed by live capture of a human-completed drag).
 *
 * Known limitation: gap detection is reliable on plain photographic backgrounds but can mis-locate
 * the notch when it blends into low-contrast regions (sky/foliage), because fullbg and bg are
 * independent JPEGs whose re-encoding noise then rivals the notch signal. Because each context id
 * allows only one-slide submission, a miss is consumed; [solve] therefore retries with a fresh
 * context id, pausing a few seconds with jitter between attempts so the access pattern stays close
 * to a human reloading the widget rather than hammering the endpoint.
 *
 * @author RollW
 */
@Service
class EastMoneyCaptchaSolver(
    private val client: CaptchaHttpClient,
    private val objectMapper: ObjectMapper,
    private val cookieIdentity: EastMoneyCookieIdentity,
) {

    private val descrambler = CaptchaImageDescrambler()
    private val gapDetector = GapDetector()
    private val trajectoryBuilder = TrajectoryBuilder()

    /**
     * Returns true if this IP currently needs to pass the captcha (checkuser reports `block:true`).
     */
    fun isBlocked(channelId: String): Boolean {
        val body = runCatching { client.checkUser(channelId) }.getOrNull()
        if (body == null) {
            logger.debug("checkuser request failed; treating as not blocked; channel={}", channelId)
            return false
        }
        val json = parseJsonp(body)
        if (json == null) {
            logger.debug("checkuser returned unparseable body: {}; channel={}", body.take(120), channelId)
            return false
        }
        val blocked = json.path("block").asBoolean(false)
        logger.info("checkuser: block={}; channel={}", blocked, channelId)
        return blocked
    }

    /**
     * Attempts to pass the captcha. Retries are deliberately FEW: live testing showed that EastMoney
     * does not simply grant on any later success: accumulating failed Validate submissions from the
     * same IP degrades its standing, so a Validate that returns ReturnCode:0 AFTER several failures may
     * still NOT unblock the IP, and excess attempts trigger "too many tries" (ReturnCode:4) lockouts.
     * A single clean pass (fresh context, first-try RC:0) is what actually clears the IP. So the loop
     * stops immediately on a "too many tries" signal and keeps the attempt count low with long pauses.
     *
     * @param maxAttempts maximum number of fresh-context attempts (kept small on purpose)
     * @return true on the first Validate the server accepts
     */
    fun solve(channelId: String, maxAttempts: Int = DEFAULT_MAX_ATTEMPTS): Boolean {
        logger.info("Captcha solve started for channel {} (maxAttempts={})", channelId, maxAttempts)
        for (attempt in 1..maxAttempts) {
            logger.info("Captcha attempt {}/{}; channel={}", attempt, maxAttempts, channelId)
            val result = runCatching { attemptOnce(channelId) }
                .onFailure { error -> logger.warn("Captcha attempt {} threw; channel={}", attempt, channelId, error) }
                .getOrDefault(AttemptResult.FAILED)
            if (result == AttemptResult.PASSED) {
                logger.info("Captcha passed on attempt {}/{}; channel={}", attempt, maxAttempts, channelId)
                return true
            }
            if (result == AttemptResult.RATE_LIMITED) {
                // Hammering further only deepens the lockout; back off entirely.
                logger.warn("Captcha hit rate limit (too many tries); aborting to avoid deeper lockout; channel={}", channelId)
                return false
            }
            if (attempt < maxAttempts) {
                pauseBeforeRetry()
            }
        }
        logger.warn("Captcha not passed after {} attempts; channel={}", maxAttempts, channelId)
        return false
    }

    private fun attemptOnce(channelId: String): AttemptResult {
        val contextId = fetchContextId(channelId)
        if (contextId == null) {
            logger.warn("Captcha step failed: could not obtain a context id; channel={}", channelId)
            return AttemptResult.FAILED
        }
        logger.debug("Captcha context id obtained: {}", contextId)

        // The current widget returns type=slide on the first get for a fresh context. Calling get a
        // second time consumes the context and the server then answers ReturnCode 10 (invalid ctxid).
        val slide = requestChallenge(channelId, contextId)
        if (slide == null || slide.type != TYPE_SLIDE) {
            logger.warn("Captcha step failed: get did not return a slide challenge (type={})", slide?.type)
            return AttemptResult.FAILED
        }
        logger.debug(
            "Captcha slide challenge: ypos={} server={} fullbg={} bg={} slice={}",
            slide.ypos,
            slide.server,
            slide.fullbg,
            slide.bg,
            slide.slice,
        )

        val full = downloadImage(channelId, slide.server + slide.fullbg)
        val gap = downloadImage(channelId, slide.server + slide.bg)
        val slice = downloadImage(channelId, slide.server + slide.slice)
        if (full == null || gap == null || slice == null) {
            logger.warn(
                "Captcha step failed: image download (fullbg={}, bg={}, slice={})",
                full != null,
                gap != null,
                slice != null,
            )
            return AttemptResult.FAILED
        }

        val descrambledFull = descrambler.descramble(full)
        val descrambledGap = descrambler.descramble(gap)

        // The slice is NOT scrambled (it is the standalone puzzle piece), so it is matched as-is.
        val distance = gapDetector.detect(descrambledFull, descrambledGap, slice, slide.ypos)
        if (distance < 0) {
            logger.warn("Captcha step failed: gap detection found no slice-shaped notch")
            return AttemptResult.FAILED
        }
        logger.info(
            "Captcha gap detected: slider distance u={} (image {}x{})",
            distance,
            descrambledGap.width,
            descrambledGap.height
        )

        val trajectory = trajectoryBuilder.build(distance)
        logger.debug(
            "Captcha trajectory: elapsed={}ms points={}",
            trajectory.elapsedMillis,
            trajectory.track.count { it == ':' } + 1)

        val result = submitValidate(channelId, contextId, distance, trajectory)
        logger.info("Captcha Validate submitted with u={}: {}", distance, result)
        return result
    }

    private fun fetchContextId(channelId: String): String? {
        val body = runCatching {
            client.getContextId(channelId, cookieIdentity.browserId(channelId))
        }.getOrNull() ?: return null
        val json = runCatching {
            objectMapper.readTree(body)
        }.getOrNull() ?: return null
        return json.path("contextid").asString("").ifEmpty { null }
    }

    private fun requestChallenge(channelId: String, contextId: String): SlideChallenge? {
        val request = XxteaCipher.encryptToBase64(buildGetPlaintext(contextId), CaptchaConstants.KEY)
        val body = client.get(channelId, contextId, request, nextNonce())
        val json = parseJsonp(body) ?: return null
        if (json.path("ReturnCode").asString("") != CaptchaConstants.RETURN_CODE_OK) {
            return null
        }
        val infoText = json.path("Data").path("CaptchaInfo").asString("")
        if (infoText.isEmpty()) {
            return null
        }
        val info = runCatching { objectMapper.readTree(infoText) }.getOrNull() ?: return null
        val server = info.path("static_servers").firstOrNull()?.asString("").orEmpty()
        return SlideChallenge(
            type = info.path("type").asString(""),
            server = if (server.startsWith("http")) server else "https://$server",
            fullbg = info.path("fullbg").asString(""),
            bg = info.path("bg").asString(""),
            slice = info.path("slice").asString(""),
            ypos = info.path("ypos").asInt(0),
        )
    }

    private fun submitValidate(
        channelId: String,
        contextId: String,
        distance: Int,
        trajectory: TrajectoryBuilder.Trajectory
    ): AttemptResult {
        val plaintext = buildValidatePlaintext(contextId, distance, trajectory)
        val request = XxteaCipher.encryptToBase64(plaintext, CaptchaConstants.KEY)
        val body = client.validate(channelId, contextId, request, nextNonce())
        val json = parseJsonp(body)
        if (json == null) {
            logger.warn("Captcha Validate: unparseable response: {}", body.take(200))
            return AttemptResult.FAILED
        }
        val returnCode = json.path("ReturnCode").asString("")
        val message = json.path("Msg").asString("")
        logger.info("Captcha Validate response: ReturnCode={} Msg={}", returnCode, message)
        if (returnCode in CaptchaConstants.RETURN_CODES_STOP) {
            // abuse (3) / stop (10,11): the IP is being rate-limited; hammering deepens the lockout.
            logger.warn("Captcha Validate returned stop/abuse code {}; backing off", returnCode)
            return AttemptResult.RATE_LIMITED
        }
        if (returnCode != CaptchaConstants.RETURN_CODE_OK) {
            return AttemptResult.FAILED
        }
        // Titan accepted the slide; the IP is NOT cleared until the token is posted to /api/valid.
        val token = extractValidateToken(json)
        if (token.isEmpty()) {
            logger.warn(
                "Captcha Validate RC:0 but no validate token in Data={}; cannot finalize unblock",
                json.path("Data")
            )
            return AttemptResult.FAILED
        }
        return finalizeUnblock(channelId, contextId, token)
    }

    /**
     * Extracts the `validate` token from a Titan `Validate` RC:0 response. The widget returns
     * `Data.Result` as a JSON *string* (e.g. `"{\"validate\":\"...\"}"`) which `main.js`
     * `parseJSON`-decodes before reading `.validate`; only rarely is it already an object. Reading the
     * raw node as `path("Result").path("validate")` therefore yields nothing for the common
     * string-encoded case, which is why an accepted slide previously failed to finalize the unblock.
     */
    private fun extractValidateToken(validateJson: JsonNode): String {
        val result = validateJson.path("Data").path("Result")
        val resultObject = if (result.isObject) {
            result
        } else {
            val text = result.asString("")
            if (text.isEmpty()) {
                return ""
            }
            runCatching { objectMapper.readTree(text) }.getOrNull() ?: return ""
        }
        return resultObject.path("validate").asString("")
    }

    /**
     * Posts the Titan token to the site `/api/valid` endpoint — the step that actually clears the IP.
     * Its response is plain JSON (not JSONP); the IP is cleared only on `ReturnCode:0` with
     * `Data.ValidtyCode:1`.
     */
    private fun finalizeUnblock(channelId: String, contextId: String, token: String): AttemptResult {
        val body = runCatching { client.postValid(channelId, contextId, token) }
            .onFailure { error -> logger.warn("Captcha /api/valid request threw", error) }
            .getOrDefault("")
        val json = runCatching { objectMapper.readTree(body) }.getOrNull()
        if (json == null) {
            logger.warn("Captcha /api/valid: unparseable response: {}", body.take(200))
            return AttemptResult.FAILED
        }
        val returnCode = json.path("ReturnCode").asString("")
        val validtyCode = json.path("Data").path("ValidtyCode").asString("")
        val message = json.path("Msg").asString("")
        logger.info(
            "Captcha /api/valid response: ReturnCode={} ValidtyCode={} Msg={}",
            returnCode,
            validtyCode,
            message
        )
        return if (returnCode == CaptchaConstants.RETURN_CODE_OK && validtyCode == CaptchaConstants.VALIDTY_CODE_OK) {
            // The browser's widget sets wsc_checkuser_ok on success; the bare client must do it here so
            // subsequent push2 requests carry the cleared-identity flag.
            cookieIdentity.markCheckUserOk(channelId)
            AttemptResult.PASSED
        } else {
            AttemptResult.FAILED
        }
    }

    private fun downloadImage(channelId: String, url: String) =
        runCatching {
            client.downloadImage(channelId, url)?.let { bytes -> ImageIO.read(bytes.inputStream()) }
        }.getOrNull()

    private fun buildGetPlaintext(contextId: String): String =
        "appid=${CaptchaConstants.APP_ID}|ctxid=$contextId|a=${CaptchaConstants.ACCOUNT}|p=|r=${randomFraction()}"

    private fun buildValidatePlaintext(
        contextId: String,
        distance: Int,
        trajectory: TrajectoryBuilder.Trajectory,
    ): String =
        "appid=${CaptchaConstants.APP_ID}|ctxid=$contextId|type=${CaptchaConstants.TYPE_SLIDE}" +
                "|u=$distance|d=${trajectory.track}|a=${CaptchaConstants.ACCOUNT}|p=" +
                "|t=${trajectory.elapsedMillis}|r=${randomFraction()}"

    /**
     * Parses a JSONP body (`cb({...})` or `/**/ typeof cb ... && cb({...})`) into its JSON object.
     */
    private fun parseJsonp(body: String): JsonNode? {
        val start = body.indexOf('{')
        val end = body.lastIndexOf('}')
        if (start !in 0..<end) {
            return null
        }
        return runCatching { objectMapper.readTree(body.substring(start, end + 1)) }.getOrNull()
    }

    /**
     * Sleeps a few seconds with jitter so repeated attempts resemble a person reloading the widget.
     */
    private fun pauseBeforeRetry() {
        val millis = ThreadLocalRandom.current().nextLong(RETRY_MIN_MILLIS, RETRY_MAX_MILLIS)
        runCatching { Thread.sleep(millis) }
    }

    private fun randomFraction(): String = "0." + ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_999_999_999L)

    private fun nextNonce(): Long = System.currentTimeMillis()

    /**
     * The slide challenge image references parsed from a `get` response.
     */
    private data class SlideChallenge(
        val type: String,
        val server: String,
        val fullbg: String,
        val bg: String,
        val slice: String,
        val ypos: Int,
    )

    /**
     * Outcome of a single attempt. [RATE_LIMITED] (server "too many tries") means we must stop
     * entirely rather than retry, since further attempts only deepen the IP's lockout.
     */
    private enum class AttemptResult {
        PASSED,
        FAILED,
        RATE_LIMITED,
    }

    companion object {
        private val logger = LoggerFactory.getLogger(EastMoneyCaptchaSolver::class.java)
        private const val TYPE_SLIDE = "slide"

        /**
         * Few attempts on purpose. A clean first-try pass is what unblocks the IP; piling on failed
         * submissions degrades the IP's standing (a later RC:0 may then NOT unblock) and risks a
         * "too many tries" lockout. Better to give up and let the source fall back than to hammer.
         */
        private const val DEFAULT_MAX_ATTEMPTS = 5

        /**
         * Long, jittered pause between the few attempts so the access pattern resembles a person
         * rather than a tight retry loop.
         */
        private const val RETRY_MIN_MILLIS = 20_000L
        private const val RETRY_MAX_MILLIS = 40_000L
    }
}
