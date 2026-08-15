package com.lamprism.stoxio.agent.credit

import com.lamprism.stoxio.agent.config.AiCreditPolicyConfigKeys
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.config.ConfigSpecification
import com.lamprism.stoxio.config.ConfigSource
import java.util.Locale
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Resolves the active AI credit policy from the standard operator configuration system.
 *
 * @author RollW
 */
@Service
class AiCreditPolicyManagerImpl(
    private val configProvider: ConfigProvider,
) : AiCreditPolicyManager {

    override fun policy(): AiCreditPolicy = AiCreditPolicy(
        accountingMode = accountingMode(),
        purchaseEnabled = configProvider[AiCreditPolicyConfigKeys.PURCHASE_ENABLED, false],
        refundEnabled = configProvider[AiCreditPolicyConfigKeys.REFUND_ENABLED, false],
        manualGrantEnabled = configProvider[AiCreditPolicyConfigKeys.MANUAL_GRANT_ENABLED, false],
        scheduledTaskChargingEnabled =
            configProvider[AiCreditPolicyConfigKeys.SCHEDULED_TASK_CHARGING_ENABLED, false],
        reservationExpirySeconds = configProvider[AiCreditPolicyConfigKeys.RESERVATION_EXPIRY_SECONDS, 180L],
        lowBalanceThresholdMicros = configProvider[AiCreditPolicyConfigKeys.LOW_BALANCE_THRESHOLD_MICROS, 0L],
    )

    @Transactional
    override fun update(policy: AiCreditPolicy): AiCreditPolicy {
        validate(policy)
        store(AiCreditPolicyConfigKeys.ACCOUNTING_MODE, policy.accountingMode.name)
        store(AiCreditPolicyConfigKeys.PURCHASE_ENABLED, policy.purchaseEnabled)
        store(AiCreditPolicyConfigKeys.REFUND_ENABLED, policy.refundEnabled)
        store(AiCreditPolicyConfigKeys.MANUAL_GRANT_ENABLED, policy.manualGrantEnabled)
        store(AiCreditPolicyConfigKeys.SCHEDULED_TASK_CHARGING_ENABLED, policy.scheduledTaskChargingEnabled)
        store(AiCreditPolicyConfigKeys.RESERVATION_EXPIRY_SECONDS, policy.reservationExpirySeconds)
        store(AiCreditPolicyConfigKeys.LOW_BALANCE_THRESHOLD_MICROS, policy.lowBalanceThresholdMicros)
        return policy()
    }

    private fun accountingMode(): AiCreditAccountingMode {
        val configured = configProvider[AiCreditPolicyConfigKeys.ACCOUNTING_MODE, "DISABLED"]
        return runCatching {
            AiCreditAccountingMode.valueOf(configured.trim().uppercase(Locale.ROOT))
        }.getOrDefault(AiCreditAccountingMode.DISABLED)
    }

    private fun validate(policy: AiCreditPolicy) {
        require(policy.reservationExpirySeconds in MIN_EXPIRY_SECONDS..MAX_EXPIRY_SECONDS) {
            "AI credit reservation expiry must be between $MIN_EXPIRY_SECONDS and $MAX_EXPIRY_SECONDS seconds."
        }
        AiCreditAmount.requireNonNegative(policy.lowBalanceThresholdMicros, "Low balance threshold")
        if (policy.refundEnabled) {
            require(policy.purchaseEnabled) { "AI credit refunds require purchases to be enabled." }
        }
    }

    private fun <T, V> store(specification: ConfigSpecification<T, V>, value: T) {
        check(configProvider.set(specification, value) != ConfigSource.NONE) {
            "AI credit policy cannot be stored by the configured provider."
        }
    }

    companion object {
        private const val MIN_EXPIRY_SECONDS = 30L
        private const val MAX_EXPIRY_SECONDS = 3_600L
    }
}
