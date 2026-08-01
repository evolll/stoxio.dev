package com.lamprism.stoxio.server.service

import com.lamprism.stoxio.job.JobExecutionStatus
import com.lamprism.stoxio.job.JobExecutor
import com.lamprism.stoxio.job.JobTriggerSource
import java.util.concurrent.Executor
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component

/**
 * Default asynchronous launcher for manually requested job runs.
 *
 * @author RollW
 */
@Component
class BackgroundJobLauncherImpl(
    private val jobExecutor: JobExecutor,
    @param:Qualifier("applicationTaskExecutor") private val executor: Executor,
) : BackgroundJobLauncher {

    private val logger = LoggerFactory.getLogger(BackgroundJobLauncherImpl::class.java)

    override fun launch(scheduleId: String): Boolean {
        val execution = jobExecutor.accept(scheduleId, JobTriggerSource.MANUAL) ?: return false
        if (execution.status != JobExecutionStatus.PENDING) {
            return true
        }
        runCatching {
            executor.execute {
                runCatching { jobExecutor.execute(execution.id) }
                    .onFailure { cause ->
                        logger.error("Background job execution failed for {}", execution.id, cause)
                    }
            }
        }.onFailure { cause ->
            logger.warn(
                "Background executor did not start accepted job execution {}; reconciler will recover it",
                execution.id,
                cause,
            )
        }
        return true
    }
}
