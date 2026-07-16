package com.lamprism.stoxio.runtime

/**
 * Signals structural corruption in the runtime state file.
 *
 * @author RollW
 */
class RuntimeStateCorruptionException : RuntimeStateException {
    constructor(message: String) : super(message)

    constructor(message: String, cause: Throwable) : super(message, cause)
}
