package com.lamprism.stoxio.server.service

import com.lamprism.stoxio.agent.history.persistence.ConversationRepository
import com.lamprism.stoxio.market.macro.persistence.MacroDataRepository
import com.lamprism.stoxio.market.macro.schedule.MacroCollectScheduler
import com.lamprism.stoxio.market.news.persistence.MarketNewsRepository
import com.lamprism.stoxio.market.news.schedule.NewsCollectScheduler
import com.lamprism.stoxio.market.persistence.QuoteRepository
import com.lamprism.stoxio.market.schedule.MarketCollectScheduler
import com.lamprism.stoxio.portfolio.holding.HoldingStatistics
import com.lamprism.stoxio.user.repository.UserRepository
import org.springframework.stereotype.Service

/**
 * Default admin service composing data from multiple domain modules. Each method assembles a
 * metadata object from the relevant repositories, keeping the controller free of persistence
 * concerns.
 *
 * @author RollW
 */
@Service
class AdminServiceImpl(
    private val userRepository: UserRepository,
    private val holdingStatistics: HoldingStatistics,
    private val conversationRepository: ConversationRepository,
    private val quoteRepository: QuoteRepository,
    private val marketNewsRepository: MarketNewsRepository,
    private val macroDataRepository: MacroDataRepository,
    private val marketCollectScheduler: MarketCollectScheduler,
    private val newsCollectScheduler: NewsCollectScheduler,
    private val macroCollectScheduler: MacroCollectScheduler,
) : AdminService {

    override fun overview(): OverviewMetadata = OverviewMetadata(
        userCount = userRepository.count(),
        holdingCount = holdingStatistics.holdingCount(),
        conversationCount = conversationRepository.count(),
        quoteCount = quoteRepository.count(),
        newsCount = marketNewsRepository.count(),
    )

    override fun collectionStatus(): CollectionStatus = CollectionStatus(
        lastQuoteTime = quoteRepository.latestTimestamp(),
        lastNewsTime = marketNewsRepository.latestPublishedAt(),
        lastMacroTime = macroDataRepository.latestTimestamp(),
    )

    override fun triggerCollection() {
        marketCollectScheduler.collect()
        newsCollectScheduler.collect()
        macroCollectScheduler.collect()
    }
}
