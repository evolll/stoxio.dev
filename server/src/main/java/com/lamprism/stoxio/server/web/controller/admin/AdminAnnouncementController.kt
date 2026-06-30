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

package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.push.notification.AnnouncementProvider
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.VisibilityRequest
import com.lamprism.stoxio.server.web.controller.notification.model.AnnouncementRequest
import com.lamprism.stoxio.server.web.controller.notification.model.AnnouncementView
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody

/**
 * Admin endpoints to manage system announcements: create, list, inspect, replace, toggle, and
 * delete. Announcements are broadcast to all users; the user-facing read side lives in
 * [com.lamprism.stoxio.server.web.controller.notification.AnnouncementController].
 *
 * @author RollW
 */
@AdminApi
class AdminAnnouncementController(
    private val announcementProvider: AnnouncementProvider,
) {

    @PostMapping("/announcements")
    fun create(
        @Valid @RequestBody request: AnnouncementRequest,
    ): HttpResponse<AnnouncementView> {
        val announcement = announcementProvider.create(
            request.type, request.title, request.content,
            request.visibility,
            request.publishedAt, request.expiresAt,
        )
        return HttpResponse.success(AnnouncementView.from(announcement))
    }

    @GetMapping("/announcements")
    fun list(): HttpResponse<List<AnnouncementView>> {
        val announcements = announcementProvider.list()
        return HttpResponse.success(announcements.map { AnnouncementView.from(it) })
    }

    @GetMapping("/announcements/{announcementId}")
    fun get(
        @PathVariable announcementId: String,
    ): HttpResponse<AnnouncementView> {
        val announcement = announcementProvider.get(announcementId)
        return HttpResponse.success(AnnouncementView.from(announcement))
    }

    @PutMapping("/announcements/{announcementId}")
    fun update(
        @PathVariable announcementId: String,
        @Valid @RequestBody request: AnnouncementRequest,
    ): HttpResponse<AnnouncementView> {
        val announcement = announcementProvider.update(
            announcementId, request.type, request.title, request.content,
            request.visibility,
            request.publishedAt, request.expiresAt,
        )
        return HttpResponse.success(AnnouncementView.from(announcement))
    }

    @PutMapping("/announcements/{announcementId}/visibility")
    fun setVisibility(
        @PathVariable announcementId: String,
        @RequestBody request: VisibilityRequest,
    ): HttpResponse<AnnouncementView> {
        val announcement = announcementProvider.setVisibility(announcementId, request.visibility)
        return HttpResponse.success(AnnouncementView.from(announcement))
    }

    @DeleteMapping("/announcements/{announcementId}")
    fun delete(
        @PathVariable announcementId: String,
    ): HttpResponse<Void> {
        announcementProvider.delete(announcementId)
        return HttpResponse.success(null)
    }
}
