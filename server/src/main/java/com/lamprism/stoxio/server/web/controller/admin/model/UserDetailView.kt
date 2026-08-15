package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.server.web.controller.user.model.UserView

/**
 * Admin user-detail payload: the user's profile plus token usage.
 *
 * @author RollW
 */
data class UserDetailView(
    val user: UserView,
    val tokenUsage: TokenUsageView,
)
