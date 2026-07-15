package com.lamprism.stoxio.server.service

import com.lamprism.stoxio.job.JobSupervisor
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
    private val jobSupervisor: JobSupervisor,
    @param:Qualifier("applicationTaskExecutor") private val executor: Executor,
) : BackgroundJobLauncher {

    private val logger = LoggerFactory.getLogger(BackgroundJobLauncherImpl::class.java)

    override fun launch(scheduleId: String): Boolean {
        if (jobSupervisor.getSchedule(scheduleId) == null) {
            return false
        }
        executor.execute {
            runCatching { jobSupervisor.runSchedule(scheduleId) }
                .onFailure { cause -> logger.error("Background job launch failed for schedule {}", scheduleId, cause) }
        }
        return true
    }
}
