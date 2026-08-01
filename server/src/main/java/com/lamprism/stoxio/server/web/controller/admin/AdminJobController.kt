package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.job.JobExecutionStatus
import com.lamprism.stoxio.job.JobRetentionReport
import com.lamprism.stoxio.job.JobScheduleStatus
import com.lamprism.stoxio.job.JobSupervisor
import com.lamprism.stoxio.server.service.BackgroundJobLauncher
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.AdminJobExecutionView
import com.lamprism.stoxio.server.web.controller.admin.model.AdminJobScheduleView
import com.lamprism.stoxio.server.web.controller.admin.model.JobScheduleEnabledRequest
import java.time.Instant
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam

/**
 * Admin endpoints for generic job schedules and execution history.
 *
 * @author RollW
 */
@AdminApi
class AdminJobController(
    private val jobSupervisor: JobSupervisor,
    private val backgroundJobLauncher: BackgroundJobLauncher,
) {

    @GetMapping("/jobs/schedules")
    fun schedules(
        @RequestParam(required = false) jobKey: String?,
        @RequestParam(required = false) status: JobScheduleStatus?,
        @RequestParam(required = false) enabled: Boolean?,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<AdminJobScheduleView>> {
        return HttpResponse.success(
            jobSupervisor.listSchedules(jobKey, status, enabled, PageRequest(page, size))
                .map { AdminJobScheduleView.from(it) },
        )
    }

    @GetMapping("/jobs/schedules/{scheduleId}")
    fun schedule(
        @PathVariable scheduleId: String,
    ): ResponseEntity<HttpResponse<AdminJobScheduleView>> {
        val schedule = jobSupervisor.getSchedule(scheduleId) ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok(HttpResponse.success(AdminJobScheduleView.from(schedule)))
    }

    @PutMapping("/jobs/schedules/{scheduleId}/enabled")
    fun setEnabled(
        @PathVariable scheduleId: String,
        @RequestBody request: JobScheduleEnabledRequest,
    ): ResponseEntity<HttpResponse<AdminJobScheduleView>> {
        val schedule = jobSupervisor.setScheduleEnabled(scheduleId, request.enabled)
            ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok(HttpResponse.success(AdminJobScheduleView.from(schedule)))
    }

    @GetMapping("/jobs/executions")
    fun executions(
        @RequestParam(required = false) scheduleId: String?,
        @RequestParam(required = false) jobKey: String?,
        @RequestParam(required = false) status: JobExecutionStatus?,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<AdminJobExecutionView>> {
        return HttpResponse.success(
            jobSupervisor.listExecutions(scheduleId, jobKey, status, PageRequest(page, size))
                .map { AdminJobExecutionView.from(it) },
        )
    }

    @GetMapping("/jobs/schedules/{scheduleId}/executions")
    fun scheduleExecutions(
        @PathVariable scheduleId: String,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<AdminJobExecutionView>> {
        return HttpResponse.success(
            jobSupervisor.listExecutions(scheduleId, null, null, PageRequest(page, size))
                .map { AdminJobExecutionView.from(it) },
        )
    }

    @PostMapping("/jobs/schedules/{scheduleId}/executions")
    fun runSchedule(
        @PathVariable scheduleId: String,
    ): ResponseEntity<HttpResponse<AdminJobExecutionView>> {
        val execution = jobSupervisor.runSchedule(scheduleId) ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok(HttpResponse.success(AdminJobExecutionView.from(execution)))
    }

    @PostMapping("/jobs/schedules/{scheduleId}/executions/background")
    fun runScheduleInBackground(
        @PathVariable scheduleId: String,
    ): ResponseEntity<HttpResponse<Unit>> {
        if (!backgroundJobLauncher.launch(scheduleId)) {
            return ResponseEntity.notFound().build()
        }
        return ResponseEntity.accepted().body(HttpResponse.success(null))
    }

    @GetMapping("/jobs/executions/{executionId}")
    fun execution(
        @PathVariable executionId: String,
    ): ResponseEntity<HttpResponse<AdminJobExecutionView>> {
        val execution = jobSupervisor.getExecution(executionId) ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok(HttpResponse.success(AdminJobExecutionView.from(execution)))
    }

    @PostMapping("/jobs/executions/{executionId}/retry")
    fun retryExecution(
        @PathVariable executionId: String,
    ): ResponseEntity<HttpResponse<AdminJobExecutionView>> {
        val execution = jobSupervisor.retryExecution(executionId)
            ?: return ResponseEntity.notFound().build()
        return ResponseEntity.accepted().body(HttpResponse.success(AdminJobExecutionView.from(execution)))
    }

    @DeleteMapping("/jobs/executions")
    fun pruneExecutions(
        @RequestParam before: Instant,
    ): HttpResponse<JobRetentionReport> {
        return HttpResponse.success(jobSupervisor.pruneBefore(before))
    }
}
