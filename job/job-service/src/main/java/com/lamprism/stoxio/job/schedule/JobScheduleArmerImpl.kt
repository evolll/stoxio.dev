package com.lamprism.stoxio.job.schedule

import com.lamprism.stoxio.job.JobExecutor
import com.lamprism.stoxio.job.JobTriggerSource
import com.lamprism.stoxio.job.persistence.JobScheduleRepository
import java.time.Instant
import java.util.concurrent.ScheduledFuture
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.scheduling.TaskScheduler
import org.springframework.stereotype.Service
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

/**
 * Arms the earliest pending time-triggered job schedule.
 *
 * @author RollW
 */
@Service
class JobScheduleArmerImpl(
    private val scheduleMaterializer: JobScheduleMaterializer,
    private val scheduleRepository: JobScheduleRepository,
    private val jobExecutor: JobExecutor,
    private val taskScheduler: TaskScheduler,
) : JobScheduleArmer {
    private val logger = LoggerFactory.getLogger(JobScheduleArmerImpl::class.java)

    private val lock = Any()

    private var armed: ScheduledFuture<*>? = null

    private var armedAt: Instant? = null

    @EventListener(ApplicationReadyEvent::class)
    fun onReady() {
        rearm()
    }

    @TransactionalEventListener(
        value = [JobScheduleChangedEvent::class],
        phase = TransactionPhase.AFTER_COMMIT,
        fallbackExecution = true,
    )
    fun onScheduleChanged() {
        rearm()
    }

    override fun rearm() {
        synchronized(lock) {
            val currentEarliest = scheduleRepository.findEarliestArmable()
            scheduleMaterializer.materializeNextTimeDeclaration(currentEarliest?.nextFireAt)
            val earliest = scheduleRepository.findEarliestArmable()
            val next = earliest?.nextFireAt
            if (next == null) {
                cancelArmed()
                return
            }
            if (armed != null && armedAt == next) {
                return
            }
            cancelArmed()
            val scheduleId = earliest.resourceId
            armedAt = next
            armed = taskScheduler.schedule({ onFire(scheduleId) }, next)
            logger.debug("Armed job schedule {} for {}", scheduleId, next)
        }
    }

    private fun onFire(scheduleId: String) {
        synchronized(lock) {
            armed = null
            armedAt = null
        }
        runCatching { jobExecutor.fire(scheduleId, JobTriggerSource.TIME) }
            .onFailure { logger.warn("Firing job schedule {} failed", scheduleId, it) }
        rearm()
    }

    private fun cancelArmed() {
        armed?.cancel(false)
        armed = null
        armedAt = null
    }
}
