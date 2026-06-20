package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.server.service.UserDataMetadata
import com.lamprism.stoxio.server.web.controller.user.model.UserView

/**
 * Admin user-detail payload: the user's profile plus aggregate counts and token usage for the
 * related-data dashboard. Each count drives a drill-in entry on the detail page.
 *
 * @author RollW
 */
data class UserDetailView(
    val user: UserView,
    val counts: UserDataCountsView,
    val tokenUsage: TokenUsageView,
) {
    companion object {
        @JvmStatic
        fun from(user: UserView, metadata: UserDataMetadata): UserDetailView = UserDetailView(
            user = user,
            counts = UserDataCountsView(
                conversations = metadata.conversationCount,
                messages = metadata.messageCount,
                holdings = metadata.holdingCount,
                transactions = metadata.transactionCount,
                watchlist = metadata.watchlistCount,
                memory = metadata.memoryCount,
                invitationUsages = metadata.invitationUsageCount,
            ),
            tokenUsage = TokenUsageView(
                inputTokens = metadata.tokenUsage.inputTokens,
                outputTokens = metadata.tokenUsage.outputTokens,
                totalTokens = metadata.tokenUsage.totalTokens,
                measuredTurns = metadata.tokenUsage.measuredTurns,
            ),
        )
    }
}
