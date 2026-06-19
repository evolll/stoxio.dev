package com.lamprism.stoxio.market.fund.schedule

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.fund.collect.FundHoldingCollector
import com.lamprism.stoxio.market.persistence.InstrumentRepository
import com.lamprism.stoxio.market.schedule.IsolatedCollection
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service

/**
 * Refreshes the disclosed constituent holdings of watched funds into the fund_holding table.
 *
 * Delegates the per-fund two-disclosure collection (latest quarterly + latest interim/annual) to
 * [FundHoldingCollector], which is shared with the on-demand read path. Holdings change only on the
 * disclosure cadence and the scrape is comparatively expensive, so reads serve from storage and this
 * runs on a low cadence.
 *
 * Like the other market schedulers this is intentionally not @Transactional: it makes blocking
 * upstream calls and each reporting date is replaced in its own transaction, so the network work
 * stays outside any transaction.
 *
 * @author RollW
 */
@Service
class FundHoldingCollectScheduler(
    private val instrumentRepository: InstrumentRepository,
    private val fundHoldingCollector: FundHoldingCollector,
) {

    private val logger = LoggerFactory.getLogger(FundHoldingCollectScheduler::class.java)

    @Scheduled(cron = "\${market.fund.holding.collect.cron:0 0 7 * * ?}")
    fun collect() {
        val funds = instrumentRepository.findWatchedByTypes(FUND_TYPES)
        if (funds.isEmpty()) {
            return
        }
        IsolatedCollection.forEachIsolated(
            logger = logger,
            items = funds,
            label = { fund -> "fund holdings for ${fund.code}" },
        ) { fund ->
            // Storage is keyed by the fund's canonical id, which is what instrument.code holds.
            fundHoldingCollector.collect(fund.code)
        }
    }

    companion object {
        private val FUND_TYPES = listOf(InstrumentType.FUND, InstrumentType.ETF)
    }
}
