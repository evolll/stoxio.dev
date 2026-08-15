package com.lamprism.stoxio.network.challenge

/**
 * Challenge vendor detected in an upstream response body.
 *
 * @author RollW
 */
enum class ChallengeVendor {
    CLOUDFLARE,
    AKAMAI,
    DATADOME,
    GENERIC_CAPTCHA,
    ACCESS_DENIED_PAGE,
}
