package com.lamprism.stoxio.push.mail

import com.lamprism.stoxio.config.ConfigReader
import com.lamprism.stoxio.runtime.RuntimeStateKey
import com.lamprism.stoxio.runtime.RuntimeStateStore
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import org.springframework.stereotype.Component

/**
 * Enforces the configured mail quota using durable node-local runtime state.
 *
 * @author RollW
 */
@Component
class RuntimeStateMailDeliveryQuota(
    private val configReader: ConfigReader,
    private val runtimeStateStore: RuntimeStateStore,
    private val clock: Clock,
) : MailDeliveryQuota {

    override fun consume(recipientCount: Int) {
        require(recipientCount > 0) { "recipientCount must be positive" }
        val dailyLimit = configReader[
            MailConfigKeys.DAILY_RECIPIENT_LIMIT,
            DEFAULT_DAILY_RECIPIENT_LIMIT,
        ]
        require(dailyLimit >= 0) { "mail.quota.daily-recipient-limit must not be negative" }
        if (dailyLimit == 0) {
            return
        }

        val resetZone = configReader[
            MailConfigKeys.QUOTA_RESET_ZONE,
            DEFAULT_RESET_ZONE,
        ]
        val quotaDate = LocalDate.now(clock.withZone(ZoneId.of(resetZone)))
        runtimeStateStore.update(STATE_KEY) { current ->
            val consumed = current
                ?.takeIf { state -> state.quotaDate == quotaDate }
                ?.consumedRecipients
                ?: 0
            if (recipientCount > dailyLimit - consumed) {
                throw MailQuotaExceededException(dailyLimit, consumed, recipientCount)
            }
            MailQuotaState(quotaDate, consumed + recipientCount)
        }
    }

    private companion object {
        private const val DEFAULT_DAILY_RECIPIENT_LIMIT = 0
        private const val DEFAULT_RESET_ZONE = "UTC"
        private val STATE_KEY = RuntimeStateKey("mail.delivery-quota", MailQuotaState::class.java)
    }
}
