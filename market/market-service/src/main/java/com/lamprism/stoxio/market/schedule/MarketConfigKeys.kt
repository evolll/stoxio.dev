package com.lamprism.stoxio.market.schedule

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import org.springframework.stereotype.Component

/**
 * Configuration items the market module contributes to the aggregated config system.
 *
 * COLLECT_CRON drives the scheduled collection cadence. All registered instruments are collected
 * automatically without explicit symbol configuration.
 *
 * @author RollW
 */
@Component
class MarketConfigKeys : ConfigSpecificationSupplier {

    /**
     * Cron expression that controls how often the collector runs. Defaults to 09:00 daily.
     */
    val collectCron: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString(COLLECT_CRON))
            .defaultValue(DEFAULT_COLLECT_CRON)
            .description("Cron expression for the scheduled market collection run")
            .build()

    /**
     * Cron expression that controls when each board's daily close is stored. Defaults to 15:30 daily,
     * just after the A-share close.
     */
    val boardCollectCron: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString(BOARD_COLLECT_CRON))
            .defaultValue(DEFAULT_BOARD_COLLECT_CRON)
            .description("Cron expression for the scheduled board daily-close run")
            .build()

    /**
     * Cron expression that controls when watched funds' disclosed holdings are refreshed. Defaults to
     * 07:00 daily; holdings only change quarterly, so a low cadence is enough to pick up a disclosure.
     */
    val fundHoldingCollectCron: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString(FUND_HOLDING_COLLECT_CRON))
            .defaultValue(DEFAULT_FUND_HOLDING_COLLECT_CRON)
            .description("Cron expression for the scheduled fund holdings collection run")
            .build()

    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = listOf(collectCron, boardCollectCron, fundHoldingCollectCron)

    companion object {
        const val COLLECT_CRON = "market.collect.cron"
        const val DEFAULT_COLLECT_CRON = "0 0 9 * * ?"
        const val BOARD_COLLECT_CRON = "market.board.collect.cron"
        const val DEFAULT_BOARD_COLLECT_CRON = "0 30 15 * * ?"
        const val FUND_HOLDING_COLLECT_CRON = "market.fund.holding.collect.cron"
        const val DEFAULT_FUND_HOLDING_COLLECT_CRON = "0 0 7 * * ?"
    }
}
