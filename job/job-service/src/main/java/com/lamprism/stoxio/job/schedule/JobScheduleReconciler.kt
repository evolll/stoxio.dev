package com.lamprism.stoxio.job.schedule

import com.lamprism.stoxio.job.JobExecutor
import com.lamprism.stoxio.job.JobTriggerSource
import com.lamprism.stoxio.job.persistence.JobExecutionRepository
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
    private val executionRepository: JobExecutionRepository,
    private val jobExecutor: JobExecutor,
    private val jobScheduleArmer: JobScheduleArmer,
    private val taskScheduler: TaskScheduler,
) {
    private val logger = LoggerFactory.getLogger(JobScheduleReconciler::class.java)

    private val lock = Any()

    private var scheduled: ScheduledFuture<*>? = null

    @EventListener(ApplicationReadyEvent::class)
    fun onReady() {
        runCatching { reconcile() }
            .onFailure { logger.warn("Initial job reconcile failed", it) }
        scheduleNextRun()
    }

    fun reconcile() {
        val now = Instant.now()
        recoverStaleExecutions(now)
        executePendingWork()
        val overdue = scheduleRepository.findOverdueBatch(now, RECONCILE_BATCH_SIZE)
        if (overdue.isNotEmpty()) {
            logger.info("Reconcile firing {} overdue job schedule(s)", overdue.size)
        }
        overdue.forEach { schedule ->
            runCatching { jobExecutor.fire(schedule.resourceId, JobTriggerSource.RECONCILE) }
                .onFailure { logger.warn("Reconcile fire of job schedule {} failed", schedule.resourceId, it) }
        }
        jobScheduleArmer.rearm()
    }

    private fun recoverStaleExecutions(now: Instant) {
        val cutoff = now.minus(STALE_EXECUTION_TIMEOUT)
        val stale = executionRepository.findStaleRunningBatch(cutoff, RECONCILE_BATCH_SIZE)
        stale.forEach { execution ->
            if (executionRepository.requeueIfStale(execution.resourceId, cutoff)) {
                logger.warn("Recovered stale job execution {}", execution.resourceId)
            }
        }
    }

    private fun executePendingWork() {
        val runnable = executionRepository.findRunnableBatch(RECONCILE_BATCH_SIZE)
        runnable.forEach { execution ->
            runCatching { jobExecutor.execute(execution.resourceId) }
                .onFailure { logger.warn("Reconcile execution {} failed", execution.resourceId, it) }
        }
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
        private val STALE_EXECUTION_TIMEOUT: Duration = Duration.ofMinutes(5)
    }
}
