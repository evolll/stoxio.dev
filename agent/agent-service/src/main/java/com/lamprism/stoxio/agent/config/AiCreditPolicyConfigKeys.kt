package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import org.springframework.stereotype.Component

/**
 * Operator-controlled feature flags and guardrails for AI credit accounting.
 *
 * @author RollW
 */
@Component
class AiCreditPolicyConfigKeys : ConfigSpecificationSupplier {

    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = SPECIFICATIONS

    companion object {

        @JvmField
        val ACCOUNTING_MODE: AttributedConfigSpecification<String, String> =
            ConfigSpecificationBuilder(ConfigKey.ofString("agent.credit.accounting-mode"))
                .defaultValue("DISABLED")
                .description("AI credit accounting mode: DISABLED, OBSERVE, or ENFORCED")
                .build()

        @JvmField
        val PURCHASE_ENABLED: AttributedConfigSpecification<Boolean, String> =
            ConfigSpecificationBuilder(ConfigKey.ofBoolean("agent.credit.purchase-enabled"))
                .defaultValue(false)
                .description("Whether users can start AI credit purchases")
                .build()

        @JvmField
        val REFUND_ENABLED: AttributedConfigSpecification<Boolean, String> =
            ConfigSpecificationBuilder(ConfigKey.ofBoolean("agent.credit.refund-enabled"))
                .defaultValue(false)
                .description("Whether verified payment refunds may be processed")
                .build()

        @JvmField
        val MANUAL_GRANT_ENABLED: AttributedConfigSpecification<Boolean, String> =
            ConfigSpecificationBuilder(ConfigKey.ofBoolean("agent.credit.manual-grant-enabled"))
                .defaultValue(false)
                .description("Whether administrators may manually grant AI credit")
                .build()

        @JvmField
        val SCHEDULED_TASK_CHARGING_ENABLED: AttributedConfigSpecification<Boolean, String> =
            ConfigSpecificationBuilder(ConfigKey.ofBoolean("agent.credit.scheduled-task-charging-enabled"))
                .defaultValue(false)
                .description("Whether scheduled AI task runs consume user AI credit")
                .build()

        @JvmField
        val RESERVATION_EXPIRY_SECONDS: AttributedConfigSpecification<Long, String> =
            ConfigSpecificationBuilder(ConfigKey.ofLong("agent.credit.reservation-expiry-seconds"))
                .defaultValue(180L)
                .description("Seconds before an unfinished AI credit reservation can be recovered")
                .build()

        @JvmField
        val LOW_BALANCE_THRESHOLD_MICROS: AttributedConfigSpecification<Long, String> =
            ConfigSpecificationBuilder(ConfigKey.ofLong("agent.credit.low-balance-threshold-micros"))
                .defaultValue(0L)
                .description("Low AI credit balance threshold in microcredits")
                .build()

        @JvmField
        val STRATEGY_JSON: AttributedConfigSpecification<String, String> =
            ConfigSpecificationBuilder(ConfigKey.ofString("agent.credit.strategy-json"))
                .defaultValue("{\"schemaVersion\":1,\"enabled\":false,\"offers\":[],\"promotions\":[]}")
                .description("Versioned declarative AI credit offers and promotions")
                .build()

        private val SPECIFICATIONS: List<AttributedConfigSpecification<*, *>> = listOf(
            ACCOUNTING_MODE,
            PURCHASE_ENABLED,
            REFUND_ENABLED,
            MANUAL_GRANT_ENABLED,
            SCHEDULED_TASK_CHARGING_ENABLED,
            RESERVATION_EXPIRY_SECONDS,
            LOW_BALANCE_THRESHOLD_MICROS,
            STRATEGY_JSON,
        )
    }
}
