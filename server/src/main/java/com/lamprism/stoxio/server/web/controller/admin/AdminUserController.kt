package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.RoleRequest
import com.lamprism.stoxio.server.web.controller.admin.model.UserStatusRequest
import com.lamprism.stoxio.server.web.controller.user.model.UserView
import com.lamprism.stoxio.user.Role
import com.lamprism.stoxio.user.UserManageService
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
    private val userSearchService: UserSearchService,
) {

    @GetMapping("/users")
    fun list(
        @RequestParam(defaultValue = "") keyword: String,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<UserView>> {
        val pageRequest = PageRequest(page, size)
        val users = if (keyword.isBlank()) {
            userSearchService.listUsers(pageRequest)
        } else {
            userSearchService.findUsers(keyword, pageRequest)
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
     * Sets the lifecycle status of a user account.
     */
    @PutMapping("/users/{userId}/status")
    fun setStatus(
        @PathVariable userId: Long,
        @RequestBody request: UserStatusRequest,
    ): HttpResponse<UserView> {
        val user = userManageService.setUserStatus(userId, request.status)
        return HttpResponse.success(UserView.from(user))
    }

    /**
     * Reassigns a user's authorization role.
     */
    @PutMapping("/users/{userId}/role")
    fun setRole(
        @PathVariable userId: Long,
        @RequestBody request: RoleRequest,
    ): HttpResponse<UserView> {
        val user = userManageService.setUserRole(userId, request.role)
        return HttpResponse.success(UserView.from(user))
    }
}

data class CreateUserRequest(
    val username: String,
    val password: String,
    val email: String,
    val role: Role? = null,
)
