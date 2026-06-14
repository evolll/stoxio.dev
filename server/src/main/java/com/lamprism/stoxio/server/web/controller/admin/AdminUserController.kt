package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.EnabledRequest
import com.lamprism.stoxio.server.web.controller.admin.model.RoleRequest
import com.lamprism.stoxio.server.web.controller.user.model.UserView
import com.lamprism.stoxio.user.Role
import com.lamprism.stoxio.user.UserManageService
import com.lamprism.stoxio.user.UserProvider
import com.lamprism.stoxio.user.UserSearchService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam

/**
 * @author RollW
 */
@AdminApi
class AdminUserController(
    private val userManageService: UserManageService,
    private val userProvider: UserProvider,
    private val userSearchService: UserSearchService,
) {

    @GetMapping("/users")
    fun list(
        @RequestParam(defaultValue = "") keyword: String,
    ): HttpResponse<List<UserView>> {
        val users = if (keyword.isBlank()) {
            userProvider.users
        } else {
            userSearchService.findUsers(keyword)
        }
        return HttpResponse.success(users.map { UserView.from(it) })
    }

    @PostMapping("/users")
    fun createUser(
        @RequestBody request: CreateUserRequest,
    ): HttpResponse<UserView> {
        val user = userManageService.createUser(
            request.username, request.password,
            request.email, request.role ?: Role.USER, true
        )
        return HttpResponse.success(UserView.from(user))
    }

    /**
     * Enables or disables a user account.
     */
    @PutMapping("/users/{id}/enabled")
    fun setEnabled(
        @PathVariable id: Long,
        @RequestBody request: EnabledRequest,
    ): HttpResponse<UserView> {
        val user = userManageService.setUserEnabled(id, request.enabled)
        return HttpResponse.success(UserView.from(user))
    }

    /**
     * Reassigns a user's authorization role.
     */
    @PutMapping("/users/{id}/role")
    fun setRole(
        @PathVariable id: Long,
        @RequestBody request: RoleRequest,
    ): HttpResponse<UserView> {
        val user = userManageService.setUserRole(id, request.role)
        return HttpResponse.success(UserView.from(user))
    }
}

data class CreateUserRequest(
    val username: String,
    val password: String,
    val email: String,
    val role: Role? = null,
)
