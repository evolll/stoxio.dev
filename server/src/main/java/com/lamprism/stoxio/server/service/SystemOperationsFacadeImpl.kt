package com.lamprism.stoxio.server.service

import com.lamprism.stoxio.agent.history.ConversationActivityStatsProvider
import com.lamprism.stoxio.market.collection.MarketCollectionOperations
import com.lamprism.stoxio.portfolio.holding.read.HoldingLotStatistics
import com.lamprism.stoxio.user.UserAccountStatistics
import org.springframework.stereotype.Service

/**
 * Default system operations facade composing data from multiple domain modules. Each method
 * assembles a metadata object from the relevant collaborators, keeping the controller free of
 * persistence concerns.
 *
 * @author RollW
 */
@Service
class SystemOperationsFacadeImpl(
    private val userAccountStatistics: UserAccountStatistics,
    private val holdingLotStatistics: HoldingLotStatistics,
    private val conversationActivityStatsProvider: ConversationActivityStatsProvider,
    private val marketCollectionOperations: MarketCollectionOperations,
) : SystemOperationsFacade {

    override fun overview(): OverviewMetadata {
        val marketStatus = marketCollectionOperations.status()
        return OverviewMetadata(
            userCount = userAccountStatistics.userCount(),
            holdingCount = holdingLotStatistics.positionCount(),
            conversationCount = conversationActivityStatsProvider.conversationCount(),
            quoteCount = marketStatus.quoteCount,
            newsCount = marketStatus.newsCount,
        )
    }

    override fun collectionStatus(): CollectionStatus {
        val status = marketCollectionOperations.status()
        return CollectionStatus(
            lastQuoteTime = status.lastQuoteTime,
            lastNewsTime = status.lastNewsTime,
            lastMacroTime = status.lastMacroTime,
        )
    }

    override fun triggerCollection() {
        marketCollectionOperations.collect()
    }
}
