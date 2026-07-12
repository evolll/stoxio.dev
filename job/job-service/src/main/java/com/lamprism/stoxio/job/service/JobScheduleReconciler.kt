package com.lamprism.stoxio.job.service

import com.lamprism.stoxio.job.JobExecutor
import com.lamprism.stoxio.job.JobTriggerSource
import com.lamprism.stoxio.job.persistence.JobScheduleRepository
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ScheduledFuture
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.scheduling.TaskScheduler
import org.springframework.stereotype.Service

/**
 * Slow safety net for missed in-memory timer arms.
 *
 * @author RollW
 */
@Service
class JobScheduleReconciler(
    private val scheduleRepository: JobScheduleRepository,
    private val jobExecutor: JobExecutor,
    private val schedulerService: JobSchedulerService,
    private val taskScheduler: TaskScheduler,
) {
    private val logger = LoggerFactory.getLogger(JobScheduleReconciler::class.java)

    private val lock = Any()

    private var scheduled: ScheduledFuture<*>? = null

    @EventListener(ApplicationReadyEvent::class)
    fun onReady() {
        scheduleNextRun()
    }

    fun reconcile() {
        val overdue = scheduleRepository.findOverdueBatch(Instant.now(), RECONCILE_BATCH_SIZE)
        if (overdue.isEmpty()) {
            return
        }
        logger.info("Reconcile firing {} overdue job schedule(s)", overdue.size)
        overdue.forEach { schedule ->
            runCatching { jobExecutor.fire(schedule.resourceId, JobTriggerSource.RECONCILE) }
                .onFailure { logger.warn("Reconcile fire of job schedule {} failed", schedule.resourceId, it) }
        }
        schedulerService.rearm()
    }

    private fun scheduleNextRun() {
        synchronized(lock) {
            scheduled?.cancel(false)
            scheduled = taskScheduler.schedule({ onScheduledRun() }, Instant.now().plus(RECONCILE_INTERVAL))
        }
    }

    private fun onScheduledRun() {
        runCatching { reconcile() }
            .onFailure { logger.warn("Job schedule reconcile failed", it) }
        scheduleNextRun()
    }

    companion object {
        private const val RECONCILE_BATCH_SIZE = 100
        private val RECONCILE_INTERVAL: Duration = Duration.ofMinutes(5)
    }
}
