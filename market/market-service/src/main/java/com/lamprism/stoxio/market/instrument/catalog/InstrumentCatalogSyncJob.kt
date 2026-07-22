package com.lamprism.stoxio.market.instrument.catalog

import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.job.JobDefinition
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobRunner
import com.lamprism.stoxio.job.JobScheduleContributor
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import com.lamprism.stoxio.market.instrument.InstrumentCatalogSource
import com.lamprism.stoxio.market.instrument.InstrumentCatalogSynchronizer
import org.springframework.stereotype.Service

/**
 * Synchronizes complete upstream instrument catalogs through the shared job infrastructure.
 *
 * @author RollW
 */
@Service
class InstrumentCatalogSyncJob(
    private val catalogSources: List<InstrumentCatalogSource>,
    private val catalogSynchronizer: InstrumentCatalogSynchronizer,
) : JobRunner, JobScheduleContributor {

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Instrument Catalog Sync",
        description = "Synchronizes complete instrument catalogs and soft lifecycle states.",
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
                    title = "Instrument catalog sync",
                    description = "Weekly synchronization of complete instrument catalogs.",
                ),
            ),
        )
    }

    override fun run(context: JobContext): JobResult {
        require(catalogSources.isNotEmpty()) {
            "At least one instrument catalog source must be configured."
        }
        val orderedSources = catalogSources.sortedBy(InstrumentCatalogSource::sourceName)
        require(orderedSources.map(InstrumentCatalogSource::sourceName).distinct().size == orderedSources.size) {
            "Instrument catalog source names must be unique."
        }
        val reports = orderedSources.map(catalogSynchronizer::synchronize)
        val observedCount = reports.sumOf { report -> report.observedCount }
        val missingCount = reports.sumOf { report -> report.missingCount }
        return JobResult(
            summary = "Instrument catalog sync completed for ${reports.size} sources.",
            metrics = mapOf(
                "sourceCount" to reports.size,
                "observedCount" to observedCount,
                "missingCount" to missingCount,
            ),
        )
    }

    companion object {
        private const val JOB_KEY = "market.instrument.catalog.sync"
        private const val DEFAULT_SCHEDULE_KEY = "market.instrument.catalog.sync.default"
        private const val DEFAULT_CRON = "0 30 3 * * MON"
        private const val DEFAULT_ZONE = "Asia/Shanghai"
    }
}
