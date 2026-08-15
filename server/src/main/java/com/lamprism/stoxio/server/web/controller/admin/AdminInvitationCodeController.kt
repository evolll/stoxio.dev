/*
 * Copyright (C) 2023-2026 RollW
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

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.security.authentication.registration.invitation.InvitationCodeProvider
import com.lamprism.stoxio.security.authentication.registration.invitation.InvitationCodeRules
import com.lamprism.stoxio.security.authorization.PrivilegedUser
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.EnabledRequest
import com.lamprism.stoxio.server.web.controller.admin.model.GenerateInvitationCodeRequest
import com.lamprism.stoxio.server.web.controller.admin.model.InvitationCodeUsageView
import com.lamprism.stoxio.server.web.controller.admin.model.InvitationCodeView
import com.lamprism.stoxio.user.UserProvider
import com.lamprism.stoxio.user.UserViewException
import jakarta.validation.Valid
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam

/**
 * Admin endpoints to batch-generate, list, trace, toggle, and delete invitation codes. The trace
 * endpoint joins each usage to the user it registered so an admin can see who a code brought in.
 *
 * @author RollW
 */
@AdminApi
class AdminInvitationCodeController(
    private val invitationCodeProvider: InvitationCodeProvider,
    private val userProvider: UserProvider,
) {

    /**
     * Batch-generates invitation codes owned by the current admin.
     */
    @PostMapping("/invitation-codes")
    fun generate(
        @Valid @RequestBody request: GenerateInvitationCodeRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<List<InvitationCodeView>> {
        val codes = invitationCodeProvider.batchGenerate(
            count = request.count,
            maxUses = request.maxUses,
            expiresAt = request.expiresAt ?: InvitationCodeRules.NEVER_EXPIRES,
            operatorId = user.userId,
            metadata = request.toMetadata(),
        )
        return HttpResponse.success(codes.map { InvitationCodeView.from(it) })
    }

    /**
     * Lists invitation codes, optionally filtered to those created by the given admin.
     */
    @GetMapping("/invitation-codes")
    fun list(
        @RequestParam(required = false) createdBy: Long?,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<InvitationCodeView>> {
        return HttpResponse.success(
            invitationCodeProvider.list(createdBy, PageRequest(page, size))
                .map { InvitationCodeView.from(it) },
        )
    }

    /**
     * Lists redemption records across all codes, filtered by the user who redeemed them.
     */
    @GetMapping("/invitation-codes/usages")
    fun usagesByUser(
        @RequestParam userId: Long,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<InvitationCodeUsageView>> {
        val usages = invitationCodeProvider.listUsagesByUser(userId, PageRequest(page, size))
        return HttpResponse.success(usages.map { usage ->
            InvitationCodeUsageView.from(
                usage,
                try {
                    userProvider.getUser(usage.userId)
                } catch (e: UserViewException) {
                    null
                },
            )
        })
    }

    /**
     * Lists the redemption records of a code, each joined to the user it registered.
     */
    @GetMapping("/invitation-codes/{invitationCodeId}/usages")
    fun usages(
        @PathVariable invitationCodeId: Long,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<InvitationCodeUsageView>> {
        val usages = invitationCodeProvider.listUsages(invitationCodeId, PageRequest(page, size))
        return HttpResponse.success(usages.map { usage ->
            InvitationCodeUsageView.from(
                usage,
                try {
                    userProvider.getUser(usage.userId)
                } catch (e: UserViewException) {
                    null
                },
            )
        })
    }

    /**
     * Enables or disables an invitation code.
     */
    @PutMapping("/invitation-codes/{invitationCodeId}/enabled")
    fun setEnabled(
        @PathVariable invitationCodeId: Long,
        @RequestBody request: EnabledRequest,
    ): HttpResponse<InvitationCodeView> {
        val code = invitationCodeProvider.setEnabled(invitationCodeId, request.enabled)
        return HttpResponse.success(InvitationCodeView.from(code))
    }

    /**
     * Deletes an invitation code. Existing usage rows are kept for audit.
     */
    @DeleteMapping("/invitation-codes/{invitationCodeId}")
    fun delete(
        @PathVariable invitationCodeId: Long,
    ): HttpResponse<Void> {
        invitationCodeProvider.delete(invitationCodeId)
        return HttpResponse.success(null)
    }
}
