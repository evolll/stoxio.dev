package com.lamprism.stoxio.common

import tech.rollw.common.web.CommonRuntimeException
import tech.rollw.common.web.ErrorCode

/**
 * Typed application exception carrying an [ErrorCode] so the web layer can map it to a structured
 * response without string matching. Extends [CommonRuntimeException] to align with the
 * web-common exception hierarchy.
 *
 * @author RollW
 */
open class StoxioException : CommonRuntimeException {
    constructor(errorCode: ErrorCode) : super(errorCode)

    constructor(errorCode: ErrorCode, message: String, vararg args: Any?) : super(errorCode, message, *args)

    constructor(errorCode: ErrorCode, message: String, cause: Throwable, vararg args: Any?) : super(
        errorCode,
        message,
        cause,
        *args
    )

    constructor(errorCode: ErrorCode, cause: Throwable) : super(errorCode, cause)
}
