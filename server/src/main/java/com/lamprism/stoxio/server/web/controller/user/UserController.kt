package com.lamprism.stoxio.server.web.controller.user

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.security.authorization.PrivilegedUser
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.user.model.ChangePasswordRequest
import com.lamprism.stoxio.server.web.controller.user.model.UpdateEmailRequest
import com.lamprism.stoxio.server.web.controller.user.model.UserView
import com.lamprism.stoxio.user.UserProvider
import com.lamprism.stoxio.user.service.UserProfileService
import jakarta.validation.Valid
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import tech.rollw.common.web.CommonErrorCode

/**
 * Self-service profile endpoints scoped to the authenticated caller. The user identity is read from
 * the token, so a caller can only ever read or change their own account.
 *
 * @author RollW
 */
@Api
class UserController(
    private val userProvider: UserProvider,
    private val userProfileService: UserProfileService,
) {

    /**
     * Returns the current user's profile, or a not-found envelope when the account no longer exists.
     */
    @GetMapping("/user")
    fun me(@AuthenticationPrincipal user: PrivilegedUser): HttpResponse<UserView> {
        val found = userProvider.getUser(user.userId)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(UserView.from(found))
    }

    /**
     * Replaces the current user's password after verifying the current one.
     */
    @PutMapping("/user/password")
    fun changePassword(
        @Valid @RequestBody request: ChangePasswordRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<Unit> {
        userProfileService.changePassword(user.userId, request.oldPassword, request.newPassword)
        return HttpResponse.success(null)
    }

    /**
     * Changes the current user's contact email and returns the updated profile.
     */
    @PutMapping("/user/email")
    fun updateEmail(
        @Valid @RequestBody request: UpdateEmailRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<UserView> {
        // val updated = userProfileService.updateEmail(user.userId, request.email)
        // return HttpResponse.success(UserView.from(updated))
        throw UnsupportedOperationException("Cannot update email for now.")
    }
}
