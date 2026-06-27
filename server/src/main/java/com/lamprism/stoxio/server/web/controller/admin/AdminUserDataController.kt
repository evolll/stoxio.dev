package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.agent.history.AgentAdminQuery
import com.lamprism.stoxio.agent.memory.UserMemoryProvider
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.portfolio.holding.HoldingProvider
import com.lamprism.stoxio.portfolio.transaction.TransactionProvider
import com.lamprism.stoxio.portfolio.watchlist.PortfolioWatchlistProvider
import com.lamprism.stoxio.security.authentication.registration.invitation.InvitationCodeProvider
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.HoldingView
import com.lamprism.stoxio.server.web.controller.admin.model.TokenUsageView
import com.lamprism.stoxio.server.web.controller.admin.model.TransactionView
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
    private val holdingProvider: HoldingProvider,
    private val transactionProvider: TransactionProvider,
    private val watchlistProvider: PortfolioWatchlistProvider,
    private val userMemoryProvider: UserMemoryProvider,
    private val userPreferenceProvider: UserPreferenceProvider,
    private val agentAdminQuery: AgentAdminQuery,
    private val invitationCodeProvider: InvitationCodeProvider,
) {

    /**
     * User profile plus aggregate counts and token usage.
     */
    @GetMapping("/users/{id}")
    fun detail(
        @PathVariable id: Long,
    ): HttpResponse<UserDetailView> {
        val user = userProvider.getUser(id)
        val agentStats = agentAdminQuery.userAgentStats(id)
        val view = UserDetailView(
            user = UserView.from(user),
            counts = UserDataCountsView(
                conversations = agentStats.conversationCount,
                messages = agentStats.messageCount,
                holdings = holdingProvider.listHoldings(id).size.toLong(),
                transactions = transactionProvider.listTransactions(id).size.toLong(),
                watchlist = watchlistProvider.list(id).size.toLong(),
                memory = userMemoryProvider.listForUser(id).size.toLong(),
                invitationUsages = invitationCodeProvider.countUsagesByUser(id),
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

    @GetMapping("/users/{id}/holdings")
    fun holdings(
        @PathVariable id: Long,
    ): HttpResponse<List<HoldingView>> {
        val holdings = holdingProvider.listHoldings(id)
        return HttpResponse.success(holdings.map { HoldingView.from(it) })
    }

    @GetMapping("/users/{id}/transactions")
    fun transactions(
        @PathVariable id: Long,
    ): HttpResponse<List<TransactionView>> {
        val records = transactionProvider.listTransactions(id)
        return HttpResponse.success(records.map { TransactionView.from(it) })
    }

    @GetMapping("/users/{id}/watchlist")
    fun watchlist(
        @PathVariable id: Long,
    ): HttpResponse<List<WatchlistItemView>> {
        val items = watchlistProvider.list(id)
        return HttpResponse.success(items.map { WatchlistItemView.from(it) })
    }

    @GetMapping("/users/{id}/memory")
    fun memory(
        @PathVariable id: Long,
    ): HttpResponse<List<UserMemoryView>> {
        val items = userMemoryProvider.listForUser(id)
        return HttpResponse.success(items.map { UserMemoryView.from(it) })
    }

    @GetMapping("/users/{id}/preferences")
    fun preferences(
        @PathVariable id: Long,
    ): HttpResponse<List<UserPreferenceView>> {
        val map = userPreferenceProvider.getAll(id)
        val views = map.map { UserPreferenceView(it.key, it.value) }
        return HttpResponse.success(views)
    }
}
