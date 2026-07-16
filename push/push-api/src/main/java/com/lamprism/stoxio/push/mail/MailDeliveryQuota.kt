package com.lamprism.stoxio.push.mail

/**
 * Durably consumes recipient capacity before an email delivery starts.
 *
 * @author RollW
 */
interface MailDeliveryQuota {
    fun consume(recipientCount: Int)
}
