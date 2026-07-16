package com.lamprism.stoxio.runtime

/**
 * Signals that runtime state could not be read or durably updated.
 *
 * @author RollW
 */
open class RuntimeStateException : RuntimeException {
    constructor(message: String) : super(message)

    constructor(message: String, cause: Throwable) : super(message, cause)
}
