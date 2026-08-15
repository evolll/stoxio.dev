package com.lamprism.stoxio.network.defense

/**
 * Result of one site defense unblock attempt.
 *
 * @author RollW
 */
enum class SiteDefenseUnblockResult {
    PASSED,
    FAILED,
    RATE_LIMITED,
    NOT_SUPPORTED,
    NOT_BLOCKED,
}
