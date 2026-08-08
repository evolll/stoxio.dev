/*
 * Copyright (C) 2026 RollW
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.lamprism.stoxio.server.web.controller.schedule

import com.lamprism.stoxio.agent.schedule.CreateScheduledTaskCommand
import com.lamprism.stoxio.agent.schedule.DeliverySpec
import com.lamprism.stoxio.agent.schedule.ScheduledTaskService
import com.lamprism.stoxio.agent.schedule.TaskDeliveryChannelAvailability
import com.lamprism.stoxio.agent.schedule.TaskTrigger
import com.lamprism.stoxio.agent.schedule.TaskTriggerType
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.security.authorization.PrivilegedUser
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.schedule.model.ScheduledTaskEnabledRequest
import com.lamprism.stoxio.server.web.controller.schedule.model.ScheduledTaskRequest
import com.lamprism.stoxio.server.web.controller.schedule.model.ScheduledTaskRunView
import com.lamprism.stoxio.server.web.controller.schedule.model.ScheduledTaskView
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import tech.rollw.common.web.CommonErrorCode

/**
 * The caller's scheduled tasks, a RESTful resource under `/user/tasks`. Each task is owned by the
 * authenticated user; ownership is enforced as not-found so one user cannot probe another's tasks.
 *
 * @author RollW
 */
@Api
class ScheduledTaskController(
    private val scheduledTaskService: ScheduledTaskService,
    private val deliveryChannelAvailability: TaskDeliveryChannelAvailability,
) {

    /**
     * Lists the caller's scheduled tasks.
     */
    @GetMapping("/user/tasks")
    fun list(
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<List<ScheduledTaskView>> {
        val tasks = scheduledTaskService.listForUser(user.userId)
        return HttpResponse.success(tasks.map { ScheduledTaskView.from(it) })
    }

    /**
     * Creates a scheduled task for the caller.
     */
    @PostMapping("/user/tasks")
    fun create(
        @Valid @RequestBody request: ScheduledTaskRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<ScheduledTaskView> {
        val command = CreateScheduledTaskCommand(
            userId = user.userId,
            title = request.title.orEmpty(),
            trigger = ownedTrigger(request.trigger!!, user.userId),
            action = request.action!!,
            delivery = parseDelivery(request.channels),
            maxRuns = request.maxRuns,
            expiresAt = request.expiresAt,
            enabled = request.enabled,
        )
        val created = scheduledTaskService.create(command)
        return HttpResponse.success(ScheduledTaskView.from(created))
    }

    /**
     * Returns one of the caller's tasks, or 404 if it does not exist or is not theirs.
     */
    @GetMapping("/user/tasks/{taskId}")
    fun get(
        @PathVariable taskId: String,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): ResponseEntity<HttpResponse<ScheduledTaskView>> {
        val task = scheduledTaskService.get(user.userId, taskId)
            ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok(HttpResponse.success(ScheduledTaskView.from(task)))
    }

    /**
     * Returns successful runs for one of the caller's tasks, newest first.
     */
    @GetMapping("/user/tasks/{taskId}/runs")
    fun runs(
        @PathVariable taskId: String,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<List<ScheduledTaskRunView>> {
        return HttpResponse.success(
            scheduledTaskService.listRuns(user.userId, taskId).map { ScheduledTaskRunView.from(it) },
        )
    }

    /**
     * Enables or disables a task (a sub-resource so the toggle is its own idempotent PUT).
     */
    @PutMapping("/user/tasks/{taskId}/enabled")
    fun setEnabled(
        @PathVariable taskId: String,
        @RequestBody request: ScheduledTaskEnabledRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): ResponseEntity<HttpResponse<ScheduledTaskView>> {
        val updated = scheduledTaskService.setEnabled(user.userId, taskId, request.enabled)
            ?: return ResponseEntity.notFound().build()
        return ResponseEntity.ok(HttpResponse.success(ScheduledTaskView.from(updated)))
    }

    /**
     * Cancels (logically removes) one of the caller's tasks.
     */
    @DeleteMapping("/user/tasks/{taskId}")
    fun delete(
        @PathVariable taskId: String,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<Void> {
        scheduledTaskService.cancel(user.userId, taskId)
        return HttpResponse.success(null)
    }

    private fun parseDelivery(channels: List<String>?): DeliverySpec =
        try {
            DeliverySpec.of(channels).also { delivery ->
                delivery.channels.firstNotNullOfOrNull(deliveryChannelAvailability::unavailableReason)?.let { reason ->
                    throw IllegalArgumentException(reason)
                }
            }
        } catch (cause: IllegalArgumentException) {
            throw StoxioException(
                CommonErrorCode.ERROR_ILLEGAL_ARGUMENT,
                cause.message ?: "Invalid delivery channels.",
                cause
            )
        }

    private fun ownedTrigger(trigger: TaskTrigger, userId: Long): TaskTrigger {
        if (trigger.type != TaskTriggerType.EVENT) {
            return trigger
        }
        val eventCondition = trigger.eventCondition
        if (eventCondition?.metric?.isPortfolioMetric() == true) {
            return trigger.copy(
                eventType = eventCondition.metric.eventType,
                instrumentId = null,
                eventKey = userId.toString(),
            )
        }
        if (trigger.eventKey != null) {
            throw StoxioException(
                CommonErrorCode.ERROR_ILLEGAL_ARGUMENT,
                "eventKey is reserved for server-owned event subjects.",
                null,
            )
        }
        return trigger
    }
}
