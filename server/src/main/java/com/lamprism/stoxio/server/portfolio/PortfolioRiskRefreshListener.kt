package com.lamprism.stoxio.server.portfolio

import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlRefreshCompletedEvent
import com.lamprism.stoxio.portfolio.analysis.risk.PortfolioRiskAnalyzer
import com.lamprism.stoxio.portfolio.analysis.risk.PortfolioRiskSnapshotReadyEvent
import com.lamprism.stoxio.user.PreferenceKeys
import com.lamprism.stoxio.user.UserPreferenceProvider
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.event.EventListener
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component

/**
 * Resolves the user's display currency at the application boundary before publishing risk results.
 *
 * @author RollW
 */
@Component
class PortfolioRiskRefreshListener(
    private val riskAnalyzer: PortfolioRiskAnalyzer,
    private val userPreferenceProvider: UserPreferenceProvider,
    private val eventPublisher: ApplicationEventPublisher,
) {
    @Async
    @EventListener
    fun onDailyPnlRefreshCompleted(event: DailyPnlRefreshCompletedEvent) {
        val currency = userPreferenceProvider.get(event.userId, PreferenceKeys.CURRENCY, DEFAULT_CURRENCY)
            ?: DEFAULT_CURRENCY
        eventPublisher.publishEvent(
            PortfolioRiskSnapshotReadyEvent(event.userId, riskAnalyzer.analyze(event.userId, currency)),
        )
    }

    private companion object {
        private const val DEFAULT_CURRENCY = "CNY"
    }
}
