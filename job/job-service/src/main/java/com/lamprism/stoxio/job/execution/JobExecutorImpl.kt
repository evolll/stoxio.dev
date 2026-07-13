package com.lamprism.stoxio.job.execution

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.job.eligibility.JobEligibilityEvaluator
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
import com.lamprism.stoxio.job.JobScheduleStatus
import com.lamprism.stoxio.job.JobTriggerSource
import com.lamprism.stoxio.job.JobTriggerType
import com.lamprism.stoxio.job.persistence.JobExecutionEntity
import com.lamprism.stoxio.job.persistence.JobExecutionRepository
import com.lamprism.stoxio.job.persistence.JobScheduleEntity
import com.lamprism.stoxio.job.persistence.JobScheduleRepository
import com.lamprism.stoxio.job.persistence.JobScheduleRepository.ManualRunClaim
import com.lamprism.stoxio.job.trigger.JobTriggerRuleRegistry
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Default job executor with short claim and settle transactions around runner execution.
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
) : JobExecutor {
    private val logger = LoggerFactory.getLogger(JobExecutorImpl::class.java)

    override fun fire(scheduleId: String, triggerSource: JobTriggerSource): JobExecution? {
        val schedule = scheduleRepository.findByResourceId(scheduleId) ?: return null
        val runner = runnerRegistry.find(schedule.jobKey)
        if (runner == null) {
            return failMissingRunner(schedule, triggerSource)
        }
        val eligibility = eligibilityFor(schedule, runner.definition.executionPolicy, triggerSource)
        if (!eligibility.eligible) {
            return skipIneligible(schedule, triggerSource, eligibility)
        }
        val claimedSchedule = claim(scheduleId, triggerSource, schedule)
        if (!claimedSchedule.claimed) {
            return skipConcurrent(schedule, triggerSource)
        }
        val runningSchedule = scheduleRepository.findByResourceId(scheduleId) ?: return null
        val execution = startExecution(runningSchedule, triggerSource)
        val startedAt = execution.startedAt ?: Instant.now()
        val context = JobContext(
            executionId = execution.resourceId,
            scheduleId = runningSchedule.resourceId,
            definitionKey = runningSchedule.definitionKey,
            jobKey = runningSchedule.jobKey,
            triggerSource = triggerSource,
            parameters = runningSchedule.parameters,
            plannedFireAt = runningSchedule.nextFireAt,
            firedAt = startedAt,
        )
        val result = runCatching { runner.run(context) }
            .getOrElse { error -> resultFromThrowable(error) }
        val status = if (result.error == null) {
            JobExecutionStatus.SUCCEEDED
        } else {
            JobExecutionStatus.FAILED
        }
        val endedAt = Instant.now()
        val completed = executionRepository.complete(execution.resourceId, status, result, endedAt) ?: execution.apply {
            this.status = status
            this.result = result
            this.endedAt = endedAt
        }
        settleAfterExecution(runningSchedule.resourceId, status, triggerSource, claimedSchedule.manualRunClaim)
        logFailure(completed)
        return completed.toJobExecution()
    }

    private fun claim(
        scheduleId: String,
        triggerSource: JobTriggerSource,
        schedule: JobScheduleEntity,
    ): ClaimedSchedule {
        if (triggerSource == JobTriggerSource.MANUAL) {
            val claim = scheduleRepository.claimForManualRun(scheduleId)
            return ClaimedSchedule(claimed = claim != null, manualRunClaim = claim)
        }
        return ClaimedSchedule(claimed = scheduleRepository.claim(schedule.resourceId), manualRunClaim = null)
    }

    private fun eligibilityFor(
        schedule: JobScheduleEntity,
        policy: JobExecutionPolicy,
        triggerSource: JobTriggerSource,
    ): JobEligibilityResult {
        if (triggerSource == JobTriggerSource.MANUAL && policy.manualRunPolicy == JobManualRunPolicy.BYPASS_ELIGIBILITY) {
            return JobEligibilityResult.allow()
        }
        val context = JobEligibilityContext(
            scheduleId = schedule.resourceId,
            definitionKey = schedule.definitionKey,
            jobKey = schedule.jobKey,
            triggerSource = triggerSource,
            plannedFireAt = schedule.nextFireAt,
            parameters = schedule.parameters,
            now = Instant.now(),
        )
        return eligibilityEvaluator.evaluate(policy, context)
    }

    private fun startExecution(schedule: JobScheduleEntity, triggerSource: JobTriggerSource): JobExecutionEntity {
        return executionRepository.save(JobExecutionEntity().apply {
            resourceId = identifierGenerator.nextId()
            scheduleId = schedule.resourceId
            jobKey = schedule.jobKey
            this.triggerSource = triggerSource
            status = JobExecutionStatus.RUNNING
            plannedFireAt = schedule.nextFireAt
            startedAt = Instant.now()
            attempt = schedule.runCount + 1
            parametersSnapshot = schedule.parameters
            metadata = JobExecutionMetadata()
        })
    }

    private fun failMissingRunner(schedule: JobScheduleEntity, triggerSource: JobTriggerSource): JobExecution {
        val error = JobError(
            code = "JOB_RUNNER_NOT_FOUND",
            message = "Job runner was not registered.",
            details = mapOf("jobKey" to schedule.jobKey),
        )
        val execution = recordTerminal(schedule, triggerSource, JobExecutionStatus.FAILED, error)
        if (triggerSource != JobTriggerSource.MANUAL) {
            scheduleRepository.settle(schedule.resourceId) {
                it.status = JobScheduleStatus.FAILED
                it.nextFireAt = null
            }
        }
        return execution.toJobExecution()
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

    private fun skipConcurrent(schedule: JobScheduleEntity, triggerSource: JobTriggerSource): JobExecution {
        val error = JobError(
            code = "JOB_CONCURRENTLY_RUNNING",
            message = "Job schedule is already running.",
        )
        return recordTerminal(schedule, triggerSource, JobExecutionStatus.SKIPPED, error).toJobExecution()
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
            attempt = schedule.runCount + 1
            parametersSnapshot = schedule.parameters
            result = JobResult(error = error)
            metadata = JobExecutionMetadata()
        })
    }

    private fun settleAfterExecution(
        scheduleId: String,
        status: JobExecutionStatus,
        triggerSource: JobTriggerSource,
        manualRunClaim: ManualRunClaim?,
    ) {
        if (triggerSource == JobTriggerSource.MANUAL && manualRunClaim != null) {
            settleAfterManualExecution(scheduleId, manualRunClaim)
            return
        }
        scheduleRepository.settle(scheduleId) { schedule ->
            val now = Instant.now()
            schedule.lastFiredAt = now
            schedule.runCount += 1
            if (status == JobExecutionStatus.FAILED) {
                schedule.status = JobScheduleStatus.FAILED
                schedule.nextFireAt = null
                return@settle
            }
            moveToNextState(schedule, now)
        }
    }

    private fun settleAfterManualExecution(scheduleId: String, claim: ManualRunClaim) {
        scheduleRepository.settle(scheduleId) { schedule ->
            schedule.lastFiredAt = Instant.now()
            schedule.runCount += 1
            schedule.status = claim.previousStatus
            schedule.nextFireAt = claim.previousNextFireAt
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
}
