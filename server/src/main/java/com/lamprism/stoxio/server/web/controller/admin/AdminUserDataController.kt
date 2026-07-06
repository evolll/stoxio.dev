package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.agent.history.ConversationActivityStatsProvider
import com.lamprism.stoxio.agent.memory.UserMemoryProvider
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.portfolio.holding.HoldingLotProvider
import com.lamprism.stoxio.portfolio.watchlist.PortfolioWatchlistProvider
import com.lamprism.stoxio.security.authentication.registration.invitation.InvitationCodeProvider
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.HoldingLotView
import com.lamprism.stoxio.server.web.controller.admin.model.TokenUsageView
import com.lamprism.stoxio.server.web.controller.admin.model.UserDataCountsView
import com.lamprism.stoxio.server.web.controller.admin.model.UserDetailView
import com.lamprism.stoxio.server.web.controller.admin.model.UserMemoryView
import com.lamprism.stoxio.server.web.controller.admin.model.UserPreferenceView
import com.lamprism.stoxio.server.web.controller.admin.model.WatchlistItemView
import com.lamprism.stoxio.server.web.controller.user.model.UserView
import com.lamprism.stoxio.user.UserPreferenceProvider
import com.lamprism.stoxio.user.UserProvider
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable

/**
 * Admin endpoints to inspect one user's related data. Each method delegates to a domain-module
 * provider that returns domain models; this controller does only the view mapping.
 *
 * @author RollW
 */
@AdminApi
class AdminUserDataController(
    private val userProvider: UserProvider,
    private val holdingLotProvider: HoldingLotProvider,
    private val watchlistProvider: PortfolioWatchlistProvider,
    private val userMemoryProvider: UserMemoryProvider,
    private val userPreferenceProvider: UserPreferenceProvider,
    private val conversationActivityStats: ConversationActivityStatsProvider,
    private val invitationCodeProvider: InvitationCodeProvider,
) {

    /**
     * User profile plus aggregate counts and token usage.
     */
    @GetMapping("/users/{userId}")
    fun detail(
        @PathVariable userId: Long,
    ): HttpResponse<UserDetailView> {
        val user = userProvider.getUser(userId)
        val agentStats = conversationActivityStats.userAgentStats(userId)
        val view = UserDetailView(
            user = UserView.from(user),
            counts = UserDataCountsView(
                conversations = agentStats.conversationCount,
                messages = agentStats.messageCount,
                holdings = holdingLotProvider.listLots(userId)
                    .map { it.instrumentId.canonical }
                    .distinct()
                    .size
                    .toLong(),
                watchlist = watchlistProvider.list(userId).size.toLong(),
                memory = userMemoryProvider.listForUser(userId).size.toLong(),
                invitationUsages = invitationCodeProvider.countUsagesByUser(userId),
            ),
            tokenUsage = TokenUsageView(
                inputTokens = agentStats.tokenUsage.inputTokens,
                outputTokens = agentStats.tokenUsage.outputTokens,
                totalTokens = agentStats.tokenUsage.totalTokens,
                measuredTurns = agentStats.tokenUsage.measuredTurns,
            ),
        )
        return HttpResponse.success(view)
    }

    @GetMapping("/users/{userId}/holdings")
    fun holdings(
        @PathVariable userId: Long,
    ): HttpResponse<List<HoldingLotView>> {
        val lots = holdingLotProvider.listLots(userId)
        return HttpResponse.success(lots.map { HoldingLotView.from(it) })
    }

    @GetMapping("/users/{userId}/watchlist")
    fun watchlist(
        @PathVariable userId: Long,
    ): HttpResponse<List<WatchlistItemView>> {
        val items = watchlistProvider.list(userId)
        return HttpResponse.success(items.map { WatchlistItemView.from(it) })
    }

    @GetMapping("/users/{userId}/memory")
    fun memory(
        @PathVariable userId: Long,
    ): HttpResponse<List<UserMemoryView>> {
        val items = userMemoryProvider.listForUser(userId)
        return HttpResponse.success(items.map { UserMemoryView.from(it) })
    }

    @GetMapping("/users/{userId}/preferences")
    fun preferences(
        @PathVariable userId: Long,
    ): HttpResponse<List<UserPreferenceView>> {
        val map = userPreferenceProvider.getAll(userId)
        val views = map.map { UserPreferenceView(it.key, it.value) }
        return HttpResponse.success(views)
    }
}
