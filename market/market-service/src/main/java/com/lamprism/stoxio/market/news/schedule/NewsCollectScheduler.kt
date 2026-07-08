package com.lamprism.stoxio.market.news.schedule

import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.job.JobDefinition
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobRunner
import com.lamprism.stoxio.job.JobScheduleContributor
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollection
import com.lamprism.stoxio.market.news.ingest.NewsRetention
import com.lamprism.stoxio.market.schedule.IsolatedCollection
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Periodically refreshes stored news for the configured category set.
 *
 * Collection goes through [NewsCollection], which fetches from every supporting source and stores
 * what it fetched in the same call. Scheduled and on-demand collection therefore share one
 * fetch-and-store path, so this scheduler only has to drive the cadence and category set.
 *
 * @author RollW
 */
@Service
class NewsCollectScheduler(
    private val newsCollection: NewsCollection,
    private val newsRetention: NewsRetention,
) : JobRunner, JobScheduleContributor {

    private val logger = LoggerFactory.getLogger(NewsCollectScheduler::class.java)

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "News Collection",
        description = "Collects configured news categories and prunes stale news.",
    )

    override fun schedules(): List<JobScheduleDefinition> {
        return listOf(
            JobScheduleDefinition(
                definitionKey = DEFAULT_SCHEDULE_KEY,
                jobKey = JOB_KEY,
                trigger = JobTrigger(
                    type = JobTriggerType.CRON,
                    cron = DEFAULT_CRON,
                    zone = DEFAULT_ZONE,
                ),
                metadata = JobScheduleMetadata(
                    title = "News collection",
                    description = "Periodic category news collection and stale news pruning.",
                ),
            ),
        )
    }

    override fun run(context: JobContext): JobResult {
        collect()
        return JobResult(summary = "News collection completed.")
    }

    fun collect() {
        IsolatedCollection.forEachIsolated(
            logger = logger,
            items = CATEGORIES,
            label = { name -> "news category $name" },
        ) { name ->
            val category = resolve(name)
            if (category != null) {
                newsCollection.collectCategory(category, DEFAULT_LIMIT)
            }
        }
        val pruned = newsRetention.prune()
        if (pruned > 0) {
            logger.info("Pruned {} stale low-value news items", pruned)
        }
    }

    private fun resolve(name: String): NewsCategory? =
        runCatching { NewsCategory.valueOf(name.trim().uppercase()) }
            .getOrElse {
                logger.warn("Ignoring unknown news category {}", name)
                null
            }

    companion object {
        private const val JOB_KEY = "market.news.collect"
        private const val DEFAULT_SCHEDULE_KEY = "market.news.collect.default"
        private const val DEFAULT_CRON = "0 */30 * * * ?"
        private const val DEFAULT_ZONE = "Asia/Shanghai"
        private const val DEFAULT_LIMIT = 20

        private val CATEGORIES: Set<String> = NewsCategory.entries.map { it.name }.toSet()
    }
}
