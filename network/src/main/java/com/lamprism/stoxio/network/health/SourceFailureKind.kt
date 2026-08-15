package com.lamprism.stoxio.network.health

enum class SourceFailureKind {
    TRANSIENT,
    RATE_LIMITED,
    ACCESS_DENIED,
    CAPTCHA,
    PARSER_ERROR,
    INVALID_RESPONSE,
    AUTHENTICATION_ERROR,
    ;

    companion object {

        @JvmStatic
        fun from(cause: Throwable?): SourceFailureKind {
            return SourceFailureDetails.from(cause).kind
        }
    }
}
