package com.lamprism.stoxio.common.http

import tech.rollw.common.web.ErrorCode

/**
 * Unified API response envelope. Every controller method returns this so the client sees a
 * consistent shape: code + message + data.
 *
 * @author RollW
 */
data class HttpResponse<T>(
    val code: String,
    val message: String,
    val data: T?,
) {
    companion object {

        @JvmStatic
        fun <T> success(data: T?): HttpResponse<T> = HttpResponse(
            code = "00000",
            message = "Success",
            data = data,
        )

        @JvmStatic
        fun <T> of(errorCode: ErrorCode): HttpResponse<T> = HttpResponse(
            code = errorCode.code,
            message = errorCode.name,
            data = null,
        )

        @JvmStatic
        fun <T> of(errorCode: ErrorCode, message: String): HttpResponse<T> = HttpResponse(
            code = errorCode.code,
            message = message,
            data = null,
        )
    }
}
