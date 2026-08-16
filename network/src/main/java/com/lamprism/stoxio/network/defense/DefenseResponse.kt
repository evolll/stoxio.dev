package com.lamprism.stoxio.network.defense

import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import org.springframework.http.HttpHeaders

/**
 * Raw HTTP response carried by a successful defense outcome.
 *
 * @author RollW
 */
data class DefenseResponse(
    val statusCode: Int,
    val headers: HttpHeaders,
    val body: ByteArray,
) {

    /**
     * Decodes the response body with [charset], defaulting to UTF-8.
     */
    fun bodyAsString(charset: Charset = StandardCharsets.UTF_8): String =
        String(body, charset)
}
