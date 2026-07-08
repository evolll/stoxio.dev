package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.job.JobDefinition
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobRunner
import com.lamprism.stoxio.job.JobScheduleContributor
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import java.time.Clock
import java.time.ZoneOffset
import org.springframework.stereotype.Component

/**
 * Records impacts for instrument events whose effective date has arrived.
 *
 * @author RollW
 */
@Component
class InstrumentEventImpactJob(
    private val dueInstrumentEventQuery: DueInstrumentEventQuery,
    private val instrumentEventImpactRecorder: InstrumentEventImpactRecorder,
    private val clock: Clock,
) : JobRunner, JobScheduleContributor {

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Instrument Event Impact Recording",
        description = "Records portfolio impacts for due instrument events.",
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
                    title = "Instrument event impact recording",
                    description = "Daily portfolio impact recording for due instrument events.",
                ),
            ),
        )
    }

    override fun run(context: JobContext): JobResult {
        val recorded = recordDueImpacts()
        return JobResult(
            summary = "Instrument event impact recording completed.",
            metrics = mapOf("events" to recorded),
        )
    }

    fun recordDueImpacts(): Int {
        val today = clock.instant().atZone(ZoneOffset.UTC).toLocalDate()
        val events = dueInstrumentEventQuery.dueOnOrBefore(today)
        for (event in events) {
            instrumentEventImpactRecorder.recordImpacts(event)
        }
        return events.size
    }

    companion object {
        private const val JOB_KEY = "portfolio.instrument-event.impact-record"
        private const val DEFAULT_SCHEDULE_KEY = "portfolio.instrument-event.impact-record.default"
        private const val DEFAULT_CRON = "0 20 7 * * ?"
        private const val DEFAULT_ZONE = "Asia/Shanghai"
    }
}
