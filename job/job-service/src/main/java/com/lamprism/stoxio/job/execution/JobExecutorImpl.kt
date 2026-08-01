package com.lamprism.stoxio.job.execution

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.job.JobEligibilityContext
import com.lamprism.stoxio.job.JobEligibilityResult
import com.lamprism.stoxio.job.JobError
import com.lamprism.stoxio.job.JobExecution
import com.lamprism.stoxio.job.JobExecutionMetadata
import com.lamprism.stoxio.job.JobExecutionPolicy
import com.lamprism.stoxio.job.JobExecutionStatus
import com.lamprism.stoxio.job.JobExecutor
import com.lamprism.stoxio.job.JobManualRunPolicy
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobRunner
import com.lamprism.stoxio.job.JobScheduleStatus
import com.lamprism.stoxio.job.JobTriggerSource
import com.lamprism.stoxio.job.JobTriggerType
import com.lamprism.stoxio.job.eligibility.JobEligibilityEvaluator
import com.lamprism.stoxio.job.persistence.JobExecutionEntity
import com.lamprism.stoxio.job.persistence.JobExecutionRepository
import com.lamprism.stoxio.job.persistence.JobScheduleEntity
import com.lamprism.stoxio.job.persistence.JobScheduleRepository
import com.lamprism.stoxio.job.persistence.JobScheduleRepository.ManualRunClaim
import com.lamprism.stoxio.job.trigger.JobTriggerRuleRegistry
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ScheduledFuture
import org.slf4j.LoggerFactory
import org.springframework.scheduling.TaskScheduler
import org.springframework.stereotype.Component
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate

/**
 * Persists execution intent before running jobs and recovers work through stable execution rows.
 *
 * @author RollW
 */
@Component
class JobExecutorImpl(
    private val scheduleRepository: JobScheduleRepository,
    private val executionRepository: JobExecutionRepository,
    private val runnerRegistry: JobRunnerRegistry,
    private val eligibilityEvaluator: JobEligibilityEvaluator,
    private val triggerRuleRegistry: JobTriggerRuleRegistry,
    private val identifierGenerator: IdentifierGenerator,
    private val taskScheduler: TaskScheduler,
    transactionManager: PlatformTransactionManager,
) : JobExecutor {
    private val logger = LoggerFactory.getLogger(JobExecutorImpl::class.java)
    private val transactionTemplate = TransactionTemplate(transactionManager)

    override fun accept(scheduleId: String, triggerSource: JobTriggerSource): JobExecution? {
        val schedule = scheduleRepository.findByResourceId(scheduleId) ?: return null
        val runner = runnerRegistry.find(schedule.jobKey)
        if (runner != null) {
            val eligibility = eligibilityFor(schedule, runner.definition.executionPolicy, triggerSource)
            if (!eligibility.eligible) {
                return skipIneligible(schedule, triggerSource, eligibility)
            }
        }
        return createPendingExecution(scheduleId, triggerSource)?.toJobExecution()
    }

    override fun execute(executionId: String): JobExecution? {
        val execution = executionRepository.claim(executionId)
            ?: return executionRepository.findByResourceId(executionId)?.toJobExecution()
        val schedule = scheduleRepository.findByResourceId(execution.scheduleId)
            ?: return completeMissingSchedule(execution).toJobExecution()
        val runner = runnerRegistry.find(execution.jobKey)
            ?: return completeMissingRunner(execution, schedule).toJobExecution()
        val heartbeat = startHeartbeat(execution.resourceId)
        return try {
            runExecution(execution, schedule, runner)
        } finally {
            heartbeat?.cancel(false)
        }
    }

    override fun retry(executionId: String): JobExecution? {
        val existing = executionRepository.findByResourceId(executionId) ?: return null
        return transactionTemplate.execute {
            if (!scheduleRepository.reopenForExecution(existing.scheduleId)) {
                return@execute null
            }
            val requeued = checkNotNull(executionRepository.requeueFailed(executionId)) {
                "Only failed job executions can be retried."
            }
            requeued.toJobExecution()
        }
    }

    override fun fire(scheduleId: String, triggerSource: JobTriggerSource): JobExecution? {
        val accepted = accept(scheduleId, triggerSource) ?: return null
        if (accepted.status != JobExecutionStatus.PENDING) {
            return accepted
        }
        return execute(accepted.id)
    }

    private fun createPendingExecution(
        scheduleId: String,
        triggerSource: JobTriggerSource,
    ): JobExecutionEntity? {
        return transactionTemplate.execute {
            val claimed = claimSchedule(scheduleId, triggerSource)
            if (!claimed.claimed) {
                return@execute null
            }
            val schedule = checkNotNull(scheduleRepository.findByResourceId(scheduleId)) {
                "Claimed job schedule disappeared before execution intent was stored."
            }
            executionRepository.save(JobExecutionEntity().apply {
                resourceId = identifierGenerator.nextId()
                this.scheduleId = schedule.resourceId
                jobKey = schedule.jobKey
                this.triggerSource = triggerSource
                status = JobExecutionStatus.PENDING
                plannedFireAt = schedule.nextFireAt
                startedAt = null
                attempt = 0
                parametersSnapshot = schedule.parameters
                metadata = metadataFor(claimed.manualRunClaim)
            })
        }
    }

    private fun claimSchedule(scheduleId: String, triggerSource: JobTriggerSource): ClaimedSchedule {
        if (triggerSource == JobTriggerSource.MANUAL) {
            val claim = scheduleRepository.claimForManualRun(scheduleId)
            return ClaimedSchedule(claim != null, claim)
        }
        return ClaimedSchedule(scheduleRepository.claim(scheduleId), null)
    }

    private fun metadataFor(manualRunClaim: ManualRunClaim?): JobExecutionMetadata {
        if (manualRunClaim == null) {
            return JobExecutionMetadata()
        }
        return JobExecutionMetadata(
            attributes = mapOf(
                MANUAL_PREVIOUS_STATUS to manualRunClaim.previousStatus.name,
                MANUAL_PREVIOUS_NEXT_FIRE_AT to manualRunClaim.previousNextFireAt?.toString(),
            ),
        )
    }

    private fun runExecution(
        execution: JobExecutionEntity,
        schedule: JobScheduleEntity,
        runner: JobRunner,
    ): JobExecution {
        val startedAt = execution.startedAt ?: Instant.now()
        val context = JobContext(
            executionId = execution.resourceId,
            scheduleId = execution.scheduleId,
            definitionKey = schedule.definitionKey,
            jobKey = execution.jobKey,
            triggerSource = execution.triggerSource,
            parameters = execution.parametersSnapshot,
            plannedFireAt = execution.plannedFireAt,
            firedAt = startedAt,
            attempt = execution.attempt,
            maxAttempts = MAX_ATTEMPTS,
        )
        val result = runCatching { runner.run(context) }
            .getOrElse { error -> resultFromThrowable(error) }
        if (result.error != null && execution.attempt < MAX_ATTEMPTS) {
            val retrying = executionRepository.scheduleRetry(execution.resourceId, result) ?: execution
            logger.warn(
                "Job execution {} failed on attempt {} and will retry",
                execution.resourceId,
                execution.attempt,
            )
            return retrying.toJobExecution()
        }

        val status = if (result.error == null) {
            JobExecutionStatus.SUCCEEDED
        } else {
            JobExecutionStatus.FAILED
        }
        val completed = executionRepository.complete(execution.resourceId, status, result, Instant.now()) ?: execution
        settleAfterExecution(schedule.resourceId, completed)
        logFailure(completed)
        return completed.toJobExecution()
    }

    private fun startHeartbeat(executionId: String): ScheduledFuture<*>? {
        return runCatching {
            taskScheduler.scheduleAtFixedRate(
                { runCatching { executionRepository.heartbeat(executionId) } },
                HEARTBEAT_INTERVAL,
            )
        }.onFailure { cause ->
            logger.warn("Failed to start heartbeat for job execution {}", executionId, cause)
        }.getOrNull()
    }

    private fun eligibilityFor(
        schedule: JobScheduleEntity,
        policy: JobExecutionPolicy,
        triggerSource: JobTriggerSource,
    ): JobEligibilityResult {
        if (triggerSource == JobTriggerSource.MANUAL && policy.manualRunPolicy == JobManualRunPolicy.BYPASS_ELIGIBILITY) {
            return JobEligibilityResult.allow()
        }
        return eligibilityEvaluator.evaluate(
            policy,
            JobEligibilityContext(
                scheduleId = schedule.resourceId,
                definitionKey = schedule.definitionKey,
                jobKey = schedule.jobKey,
                triggerSource = triggerSource,
                plannedFireAt = schedule.nextFireAt,
                parameters = schedule.parameters,
                now = Instant.now(),
            ),
        )
    }

    private fun skipIneligible(
        schedule: JobScheduleEntity,
        triggerSource: JobTriggerSource,
        eligibility: JobEligibilityResult,
    ): JobExecution {
        val error = eligibility.error ?: JobError(
            code = "JOB_NOT_ELIGIBLE",
            message = "Job candidate was not eligible.",
        )
        val execution = recordTerminal(schedule, triggerSource, JobExecutionStatus.SKIPPED, error)
        if (triggerSource != JobTriggerSource.MANUAL) {
            advanceAfterSkipped(schedule.resourceId)
        }
        return execution.toJobExecution()
    }

    private fun recordTerminal(
        schedule: JobScheduleEntity,
        triggerSource: JobTriggerSource,
        status: JobExecutionStatus,
        error: JobError,
    ): JobExecutionEntity {
        val now = Instant.now()
        return executionRepository.save(JobExecutionEntity().apply {
            resourceId = identifierGenerator.nextId()
            scheduleId = schedule.resourceId
            jobKey = schedule.jobKey
            this.triggerSource = triggerSource
            this.status = status
            plannedFireAt = schedule.nextFireAt
            startedAt = now
            endedAt = now
            attempt = 0
            parametersSnapshot = schedule.parameters
            result = JobResult(error = error)
            metadata = JobExecutionMetadata()
        })
    }

    private fun completeMissingSchedule(execution: JobExecutionEntity): JobExecutionEntity {
        return completeInfrastructureFailure(
            execution,
            "JOB_SCHEDULE_NOT_FOUND",
            "Job schedule was not found.",
        )
    }

    private fun completeMissingRunner(
        execution: JobExecutionEntity,
        schedule: JobScheduleEntity,
    ): JobExecutionEntity {
        val completed = completeInfrastructureFailure(
            execution,
            "JOB_RUNNER_NOT_FOUND",
            "Job runner was not registered.",
        )
        if (execution.triggerSource != JobTriggerSource.MANUAL) {
            scheduleRepository.settle(schedule.resourceId) {
                it.status = JobScheduleStatus.FAILED
                it.nextFireAt = null
            }
        } else {
            settleAfterManualExecution(schedule.resourceId, execution.metadata)
        }
        return completed
    }

    private fun completeInfrastructureFailure(
        execution: JobExecutionEntity,
        code: String,
        message: String,
    ): JobExecutionEntity {
        val result = JobResult(
            error = JobError(
                code = code,
                message = message,
                details = mapOf("jobKey" to execution.jobKey),
            ),
        )
        return executionRepository.complete(
            execution.resourceId,
            JobExecutionStatus.FAILED,
            result,
            Instant.now(),
        ) ?: execution
    }

    private fun settleAfterExecution(scheduleId: String, execution: JobExecutionEntity) {
        if (execution.triggerSource == JobTriggerSource.MANUAL) {
            settleAfterManualExecution(scheduleId, execution.metadata)
            return
        }
        scheduleRepository.settle(scheduleId) { schedule ->
            val now = Instant.now()
            schedule.lastFiredAt = now
            schedule.runCount += 1
            if (execution.status == JobExecutionStatus.FAILED) {
                schedule.status = JobScheduleStatus.FAILED
                schedule.nextFireAt = null
                return@settle
            }
            moveToNextState(schedule, now)
        }
    }

    private fun settleAfterManualExecution(scheduleId: String, metadata: JobExecutionMetadata) {
        val previousStatus = (metadata.attributes[MANUAL_PREVIOUS_STATUS] as? String)
            ?.let { value -> runCatching { JobScheduleStatus.valueOf(value) }.getOrNull() }
            ?: JobScheduleStatus.PENDING
        val previousNextFireAt = (metadata.attributes[MANUAL_PREVIOUS_NEXT_FIRE_AT] as? String)
            ?.let { value -> runCatching { Instant.parse(value) }.getOrNull() }
        scheduleRepository.settle(scheduleId) { schedule ->
            schedule.lastFiredAt = Instant.now()
            schedule.runCount += 1
            schedule.status = previousStatus
            schedule.nextFireAt = previousNextFireAt
        }
    }

    private fun advanceAfterSkipped(scheduleId: String) {
        scheduleRepository.settle(scheduleId) { schedule ->
            moveToNextState(schedule, Instant.now())
        }
    }

    private fun moveToNextState(schedule: JobScheduleEntity, now: Instant) {
        if (schedule.triggerType == JobTriggerType.EVENT) {
            schedule.status = JobScheduleStatus.PENDING
            schedule.nextFireAt = null
            return
        }
        val next = triggerRuleRegistry.nextFireAfter(schedule.trigger, now)
        if (next == null) {
            schedule.status = JobScheduleStatus.DONE
            schedule.nextFireAt = null
            return
        }
        schedule.status = JobScheduleStatus.PENDING
        schedule.nextFireAt = next
    }

    private fun resultFromThrowable(error: Throwable): JobResult {
        return JobResult(
            error = JobError(
                code = "JOB_RUN_FAILED",
                message = error.message ?: error::class.java.simpleName,
                details = mapOf("type" to error::class.java.name),
            ),
        )
    }

    private fun logFailure(execution: JobExecutionEntity) {
        if (execution.status != JobExecutionStatus.FAILED) {
            return
        }
        logger.warn("Job execution {} failed for schedule {}", execution.resourceId, execution.scheduleId)
    }

    private data class ClaimedSchedule(
        val claimed: Boolean,
        val manualRunClaim: ManualRunClaim?,
    )

    companion object {
        private const val MAX_ATTEMPTS = 3
        private const val MANUAL_PREVIOUS_STATUS = "manualPreviousStatus"
        private const val MANUAL_PREVIOUS_NEXT_FIRE_AT = "manualPreviousNextFireAt"
        private val HEARTBEAT_INTERVAL: Duration = Duration.ofSeconds(30)
    }
}
