package com.lamprism.stoxio.push.mail

/**
 * Signals that an email would exceed the configured daily recipient quota.
 *
 * @author RollW
 */
class MailQuotaExceededException(
    val dailyLimit: Int,
    val consumedRecipients: Int,
    val requestedRecipients: Int,
) : RuntimeException(
    "Daily mail recipient quota exceeded: consumed=$consumedRecipients, " +
            "requested=$requestedRecipients, limit=$dailyLimit"
)
