package com.lamprism.stoxio.market.upstream.eastmoney.captcha

import com.lamprism.stoxio.network.http.OutboundHttpClient
import com.lamprism.stoxio.network.http.OutboundHttpRequest
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import org.springframework.util.LinkedMultiValueMap

/**
 * Thin HTTP client for the EastMoney captcha endpoints.
 *
 * It owns only transport: issuing the four captcha calls and downloading challenge images, returning
 * raw response bodies and bytes. Encryption, JSONP unwrapping, image processing, and orchestration
 * live in [EastMoneyCaptchaSolver].
 *
 * The XXTEA `request` parameter is Base64 and therefore contains `+`, `/` and `=`. A plain
 * `queryParam` would leave `+` unescaped (the server then reads it as a space and the ciphertext is
 * corrupted), so the full URL is built with the request value percent-encoded by hand and passed as a
 * pre-formed [URI] so the client does not re-encode it.
 *
 * This client deliberately bypasses [com.lamprism.stoxio.network.defense.SourceDefenseChain]: it is
 * itself part of the recovery path and must stay pinned to the exact channel being unblocked, without
 * re-entering preflight, rotation, or dedicated site defense.
 *
 * @author RollW
 */
@Service
class CaptchaHttpClient(
    private val outboundHttpClient: OutboundHttpClient,
) {

    /**
     * Calls `checkuser` and returns its raw JSONP body, e.g. `wsc_checkuser({"block":true})`.
     */
    fun checkUser(channelId: String): String {
        val request = OutboundHttpRequest(
            uri = URI.create("${CaptchaConstants.CHECK_USER_URL}?callback=wsc_checkuser"),
            method = HttpMethod.GET,
            strictChannelId = channelId,
        )
        return executeText(request)
    }

    /**
     * Requests a fresh captcha context id. The real browser posts `browserid=<qgqp_b_id>`, tying the
     * context (and the eventual IP clearance) to the visitor identity; the same id must later ride on
     * the push2 cookies. Returns the raw JSON.
     */
    fun getContextId(channelId: String, browserId: String): String {
        val form = LinkedMultiValueMap<String, String>().apply {
            add("browserid", browserId)
        }.toSingleValueMap()
        val headers = HttpHeaders().apply {
            contentType = MediaType.APPLICATION_FORM_URLENCODED
            set(HttpHeaders.REFERER, CONTEXT_REFERER)
        }
        val request = OutboundHttpRequest(
            uri = URI.create(CaptchaConstants.CONTEXT_ID_URL),
            method = HttpMethod.POST,
            headers = headers,
            body = formBody(form),
            strictChannelId = channelId,
        )
        return executeText(request)
    }

    /**
     * Calls the Titan `get` challenge endpoint with an already-encrypted [request] parameter.
     *
     * @param contextId the captcha context id
     * @param request the XXTEA-encrypted, Base64-encoded request payload
     * @param nonce a cache-busting value for the `_` query param
     * @return the raw JSONP body
     */
    fun get(channelId: String, contextId: String, request: String, nonce: Long): String {
        val headers = HttpHeaders().apply {
            set(HttpHeaders.REFERER, CaptchaConstants.REFERER)
        }
        val httpRequest = OutboundHttpRequest(
            uri = challengeUri(CaptchaConstants.CAPTCHA_GET_URL, contextId, request, nonce),
            method = HttpMethod.GET,
            headers = headers,
            strictChannelId = channelId,
        )
        return executeText(httpRequest)
    }

    /**
     * Calls the Titan `Validate` endpoint with an already-encrypted [request] parameter.
     *
     * @param contextId the captcha context id
     * @param request the XXTEA-encrypted, Base64-encoded request payload
     * @param nonce a cache-busting value for the `_` query param
     * @return the raw JSONP body
     */
    fun validate(channelId: String, contextId: String, request: String, nonce: Long): String {
        val headers = HttpHeaders().apply {
            set(HttpHeaders.REFERER, CaptchaConstants.REFERER)
        }
        val httpRequest = OutboundHttpRequest(
            uri = challengeUri(CaptchaConstants.CAPTCHA_VALIDATE_URL, contextId, request, nonce),
            method = HttpMethod.GET,
            headers = headers,
            strictChannelId = channelId,
        )
        return executeText(httpRequest)
    }

    /**
     * Posts the final unblock request to the EastMoney site `/api/valid` endpoint with the token taken
     * from a successful Titan `Validate`. This is the step that actually clears the IP block. The body
     * is form-urlencoded (`contextid=..&validateresult=..`) and the response is plain JSON.
     *
     * @param contextId the captcha context id used for the Validate
     * @param validateResult the `Data.Result.validate` token from the Titan Validate response
     * @return the raw JSON body, e.g. `{"ReturnCode":"0","Data":{"ValidtyCode":"1"}}`
     */
    fun postValid(channelId: String, contextId: String, validateResult: String): String {
        val form = LinkedMultiValueMap<String, String>().apply {
            add("contextid", contextId)
            add("validateresult", validateResult)
        }.toSingleValueMap()
        val headers = HttpHeaders().apply {
            contentType = MediaType.APPLICATION_FORM_URLENCODED
            set(HttpHeaders.REFERER, CONTEXT_REFERER)
        }
        val request = OutboundHttpRequest(
            uri = URI.create(CaptchaConstants.VALID_URL),
            method = HttpMethod.POST,
            headers = headers,
            body = formBody(form),
            strictChannelId = channelId,
        )
        return executeText(request)
    }

    /**
     * Downloads a challenge image as raw bytes.
     *
     * @param url the absolute image URL
     * @return the image bytes, or null if the body was empty
     */
    fun downloadImage(channelId: String, url: String): ByteArray? {
        val headers = HttpHeaders().apply {
            accept = listOf(MediaType.IMAGE_JPEG, MediaType.IMAGE_PNG)
            set(HttpHeaders.REFERER, CaptchaConstants.REFERER)
        }
        val request = OutboundHttpRequest(
            uri = URI.create(url),
            method = HttpMethod.GET,
            headers = headers,
            strictChannelId = channelId,
        )
        val body = outboundHttpClient.execute(request).body
        return body.takeIf { it.isNotEmpty() }
    }

    private fun executeText(request: OutboundHttpRequest): String =
        String(outboundHttpClient.execute(request).body, StandardCharsets.UTF_8)

    /**
     * Builds the get/Validate URI with the Base64 [request] fully percent-encoded so the client does
     * not mangle `+`, `/` or `=`.
     */
    private fun challengeUri(base: String, contextId: String, request: String, nonce: Long): URI {
        val encodedRequest = URLEncoder.encode(request, StandardCharsets.UTF_8.name())
        return URI.create("$base?callback=cb&ctxid=$contextId&request=$encodedRequest&_=$nonce")
    }

    private fun formBody(form: Map<String, String>): ByteArray =
        form.entries.joinToString("&") { entry ->
            "${encode(entry.key)}=${encode(entry.value)}"
        }.toByteArray(StandardCharsets.UTF_8)

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8)

    companion object {
        private const val CONTEXT_REFERER = "https://i.eastmoney.com/websitecaptcha/slidervalid"
    }
}
