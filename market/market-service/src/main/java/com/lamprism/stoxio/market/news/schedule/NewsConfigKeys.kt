package com.lamprism.stoxio.market.news.schedule

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import com.lamprism.stoxio.market.news.NewsCategory
import org.springframework.stereotype.Component

/**
 * Configuration items the news subdomain contributes to the aggregated config system.
 *
 * COLLECT_CRON drives the scheduled collection cadence and CATEGORIES lists the categories the
 * scheduler refreshes on each run.
 *
 * @author RollW
 */
@Component
class NewsConfigKeys : ConfigSpecificationSupplier {

    /**
     * Cron expression that controls how often the news collector runs. Defaults to every 30 minutes.
     */
    val collectCron: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString(NEWS_COLLECT_CRON))
            .defaultValue(DEFAULT_COLLECT_CRON)
            .description("Cron expression for the scheduled news collection run")
            .build()

    /**
     * The set of categories the scheduler collects on each run. Defaults to every category.
     */
    val categories: AttributedConfigSpecification<Set<String>, String> =
        ConfigSpecificationBuilder(ConfigKey.ofStringSet(NEWS_CATEGORIES))
            .defaultValue(DEFAULT_CATEGORIES)
            .description("News categories the scheduled collector refreshes on each run")
            .build()

    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = listOf(collectCron, categories)

    companion object {
        const val NEWS_COLLECT_CRON = "market.news.collect.cron"
        const val NEWS_CATEGORIES = "market.news.categories"
        const val DEFAULT_COLLECT_CRON = "0 */30 * * * ?"
        val DEFAULT_CATEGORIES: Set<String> = NewsCategory.entries.map { it.name }.toSet()
    }
}
