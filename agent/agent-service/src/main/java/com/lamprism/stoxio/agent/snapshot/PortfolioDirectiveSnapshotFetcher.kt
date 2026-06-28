package com.lamprism.stoxio.agent.snapshot

import com.lamprism.stoxio.portfolio.analysis.PortfolioAnalyzer
import com.lamprism.stoxio.user.UserPreferenceProvider
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Captures the user's portfolio card data using the same display currency as agent tools.
 *
 * @author RollW
 */
@Component
class PortfolioDirectiveSnapshotFetcher(
    private val analyzer: PortfolioAnalyzer,
    private val userPreferenceProvider: UserPreferenceProvider,
    private val objectMapper: ObjectMapper,
) : DirectiveSnapshotFetcher {

    override val cardType: String = "portfolio"

    override val schemaVersion: Int = 1
    override fun fetch(userId: Long, occurrence: DirectiveOccurrence): DirectiveSnapshotData? {
        val currency = userPreferenceProvider.get(userId, "currency", "CNY") ?: "CNY"
        val data = mapOf(
            "summary" to analyzer.summary(userId, currency),
            "positions" to analyzer.positions(userId, currency).map {
                mapOf(
                    "instrumentId" to it.instrumentId.canonical,
                    "name" to it.name,
                    "quantity" to it.quantity,
                    "costPrice" to it.costPrice,
                    "lastPrice" to it.lastPrice,
                    "marketValue" to it.marketValue,
                    "today" to it.today,
                    "total" to it.total,
                    "pricingStatus" to it.pricingStatus,
                )
            },
        )
        return DirectiveSnapshotData(objectMapper.writeValueAsString(data), schemaVersion)
    }
}
