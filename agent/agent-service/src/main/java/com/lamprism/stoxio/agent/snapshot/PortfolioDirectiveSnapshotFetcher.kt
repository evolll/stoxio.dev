package com.lamprism.stoxio.agent.snapshot

import com.lamprism.stoxio.portfolio.analysis.PortfolioAnalyzer
import com.lamprism.stoxio.portfolio.analysis.PortfolioPosition
import com.lamprism.stoxio.portfolio.analysis.PortfolioSummary
import com.lamprism.stoxio.portfolio.analysis.ProfitLoss
import com.lamprism.stoxio.user.UserPreferenceProvider
import org.springframework.stereotype.Component

/**
 * Captures the user's portfolio card data using the same display currency as agent tools.
 *
 * @author RollW
 */
@Component
class PortfolioDirectiveSnapshotFetcher(
    private val analyzer: PortfolioAnalyzer,
    private val userPreferenceProvider: UserPreferenceProvider,
) : DirectiveSnapshotFetcher {

    override val cardTypes: Set<String> = setOf("portfolio")

    override val schemaVersion: Int = 1
    override fun fetch(userId: Long, occurrence: DirectiveOccurrence): DirectiveSnapshotData? {
        val currency = userPreferenceProvider.get(userId, "currency", "CNY") ?: "CNY"
        val payload = PortfolioDirectiveSnapshotPayload(
            summary = summaryOf(analyzer.summary(userId, currency)),
            positions = analyzer.positions(userId, currency).map { positionOf(it) },
        )
        return DirectiveSnapshotData(payload, schemaVersion)
    }

    private fun summaryOf(summary: PortfolioSummary): PortfolioSnapshotSummary {
        return PortfolioSnapshotSummary(
            totalValue = summary.totalValue,
            today = profitLossOf(summary.today),
            total = profitLossOf(summary.total),
        )
    }

    private fun positionOf(position: PortfolioPosition): PortfolioSnapshotPosition {
        return PortfolioSnapshotPosition(
            instrumentId = position.instrumentId.canonical,
            name = position.name,
            quantity = position.quantity,
            costPrice = position.costPrice,
            lastPrice = position.lastPrice,
            marketValue = position.marketValue,
            today = profitLossOf(position.today),
            total = profitLossOf(position.total),
            pricingStatus = position.pricingStatus.name,
        )
    }

    private fun profitLossOf(profitLoss: ProfitLoss): PortfolioSnapshotProfitLoss {
        return PortfolioSnapshotProfitLoss(
            profitLoss = profitLoss.profitLoss,
            percent = profitLoss.percent,
        )
    }
}
