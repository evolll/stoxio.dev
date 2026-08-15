package com.lamprism.stoxio.market.upstream.eastmoney.captcha


/**
 * Fixed values for the EastMoney "Titan" captcha endpoints, reversed from the captcha scripts.
 *
 * These come straight from the obfuscated client config (`main.js`) and the captured `get` traffic.
 * The `appid` and `account` are constant for the quote-API captcha gate; the `password` is empty.
 * The XXTEA [KEY] is the shared key both `get` and `Validate` use to encrypt their `request` param.
 *
 * @author RollW
 */
object CaptchaConstants {

    /**
     * Endpoint that reports whether the caller's IP currently needs to pass the captcha. Returns
     * `{"block":true}` when verification is required.
     */
    const val CHECK_USER_URL = "https://i.eastmoney.com/websitecaptcha/api/checkuser"

    /**
     * Endpoint that issues a fresh captcha context id (POST, no body).
     */
    const val CONTEXT_ID_URL = "https://i.eastmoney.com/websitecaptcha/api/getcontextid"

    /**
     * Titan captcha challenge endpoint. The current widget returns `CaptchaType=slide` on the first
     * call for a fresh context id; the older two-call init-then-slide flow is no longer used.
     */
    const val CAPTCHA_GET_URL = "https://smartvcode2.eastmoney.com/Titan/api/captcha/get"

    /**
     * Titan captcha verification endpoint. The slide submission carries the gap distance and the
     * drag trajectory.
     */
    const val CAPTCHA_VALIDATE_URL = "https://smartvcode2.eastmoney.com/Titan/api/captcha/Validate"

    /**
     * Final unblock endpoint on the EastMoney site (NOT Titan). After Titan `Validate` returns
     * `ReturnCode:0`, its `Data.Result` (a JSON *string*, parsed to get the `validate` token) MUST be
     * posted here to actually clear the IP block — confirmed by live packet capture of a human-completed
     * drag and by the captcha widget's own `onSuccess` handler. Skipping this step is why an accepted
     * Titan slide previously failed to recover push2. The response is plain JSON (not JSONP): success is
     * `ReturnCode:0` with `Data.ValidtyCode:1`.
     */
    const val VALID_URL = "https://i.eastmoney.com/websitecaptcha/api/valid"

    /**
     * Referer required by the Titan endpoints (the captcha iframe origin).
     */
    const val REFERER = "https://i.eastmoney.com/"

    /**
     * XXTEA key used to encrypt the `request` parameter for both `get` and `Validate`.
     */
    const val KEY = "e98ae8878c264a7e"

    /**
     * Captcha application id for the quote-API gate, captured from the live `slidervalid.js` widget
     * configuration (2026-08).
     */
    const val APP_ID = "202504083785"

    /**
     * Captcha account for the quote-API gate.
     */
    const val ACCOUNT = "quoteapi"

    /**
     * Slide challenge type discriminator.
     */
    const val TYPE_SLIDE = "slide"

    /**
     * Success return code from `get` / `Validate`.
     */
    const val RETURN_CODE_OK = "0"

    /**
     * Success discriminator from the final `/api/valid` step: the IP is cleared only when its response
     * carries `Data.ValidtyCode == "1"` (alongside `ReturnCode == "0"`).
     */
    const val VALIDTY_CODE_OK = "1"

    /**
     * `Validate` return codes that mean the IP is being rate-limited / its standing is degraded
     * (`3` = abuse, `10`/`11` = stop), reversed from the captcha widget's `Validate` success handler.
     * On any of these the unblock loop must stop immediately rather than retry, since further attempts
     * only deepen the lockout. (Note: in the widget `4` is an abuse code on the `get` challenge step,
     * NOT on `Validate`, so it is intentionally not listed here.)
     */
    val RETURN_CODES_STOP = setOf("3", "10", "11")
}
