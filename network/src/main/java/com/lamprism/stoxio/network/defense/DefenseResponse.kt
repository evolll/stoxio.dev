package com.lamprism.stoxio.network.defense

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
)
