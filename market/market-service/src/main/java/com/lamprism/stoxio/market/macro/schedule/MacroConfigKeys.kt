package com.lamprism.stoxio.market.macro.schedule

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroRegion
import org.springframework.stereotype.Component

/**
 * Configuration items the macro data subdomain contributes to the aggregated config system.
 *
 * COLLECT_CRON drives the scheduled collection cadence, REGIONS lists the economic regions the
 * scheduler refreshes, and ENABLED_INDICATORS lists the indicators. The scheduler collects the cross
 * product of regions and indicators and the registry skips pairs no source supports.
 *
 * @author RollW
 */
@Component
class MacroConfigKeys : ConfigSpecificationSupplier {

    /**
     * Cron expression that controls how often the macro collector runs. Defaults to 06:00 daily.
     */
    val collectCron: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString(MACRO_COLLECT_CRON))
            .defaultValue(DEFAULT_COLLECT_CRON)
            .description("Cron expression for the scheduled macro data collection run")
            .build()

    /**
     * The set of regions the scheduler collects on each run. Defaults to every region.
     */
    val regions: AttributedConfigSpecification<Set<String>, String> =
        ConfigSpecificationBuilder(ConfigKey.ofStringSet(MACRO_REGIONS))
            .defaultValue(DEFAULT_REGIONS)
            .description("Economic regions the scheduled collector refreshes on each run")
            .build()

    /**
     * The set of macro indicators the scheduler collects on each run. Defaults to all indicators.
     */
    val enabledIndicators: AttributedConfigSpecification<Set<String>, String> =
        ConfigSpecificationBuilder(ConfigKey.ofStringSet(MACRO_ENABLED_INDICATORS))
            .defaultValue(DEFAULT_INDICATORS)
            .description("Macro indicators the scheduled collector refreshes on each run")
            .build()

    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = listOf(collectCron, regions, enabledIndicators)

    companion object {
        const val MACRO_COLLECT_CRON = "market.macro.collect.cron"
        const val MACRO_REGIONS = "market.macro.regions"
        const val MACRO_ENABLED_INDICATORS = "market.macro.enabled-indicators"
        const val DEFAULT_COLLECT_CRON = "0 0 6 * * ?"
        val DEFAULT_REGIONS: Set<String> = MacroRegion.entries.map { it.name }.toSet()
        val DEFAULT_INDICATORS: Set<String> = MacroIndicator.entries.map { it.name }.toSet()
    }
}
