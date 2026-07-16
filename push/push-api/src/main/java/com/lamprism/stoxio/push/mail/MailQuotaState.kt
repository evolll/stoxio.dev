package com.lamprism.stoxio.push.mail

import java.time.LocalDate

/**
 * Recipient capacity consumed during one configured mail quota day.
 *
 * @author RollW
 */
data class MailQuotaState(
    val quotaDate: LocalDate,
    val consumedRecipients: Int,
) {
    init {
        require(consumedRecipients >= 0) { "consumedRecipients must not be negative" }
    }
}
