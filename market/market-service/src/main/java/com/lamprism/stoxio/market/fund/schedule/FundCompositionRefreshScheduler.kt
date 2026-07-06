package com.lamprism.stoxio.market.fund.schedule

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.fund.collector.FundCompositionRefresher
import com.lamprism.stoxio.market.instrument.persistence.InstrumentRepository
import com.lamprism.stoxio.market.schedule.IsolatedCollection
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service

/**
 * Refreshes the disclosed compositions of watched funds into stored composition snapshots.
 *
 * Delegates the per-fund two-disclosure collection (latest quarterly + latest interim/annual) to
 * [FundCompositionRefresher]. Compositions change only on the disclosure cadence and the scrape is
 * comparatively expensive, so reads serve from the composition archive and this runs on a low cadence.
 *
 * Like the other market schedulers this is intentionally not @Transactional: it makes blocking
 * upstream calls and each reporting date is replaced in its own transaction, so the network work
 * stays outside any transaction.
 *
 * @author RollW
 */
@Service
class FundCompositionRefreshScheduler(
    private val instrumentRepository: InstrumentRepository,
    private val fundCompositionRefresher: FundCompositionRefresher,
) {

    private val logger = LoggerFactory.getLogger(FundCompositionRefreshScheduler::class.java)

    @Scheduled(cron = "\${market.fund.composition.refresh.cron:0 0 7 * * ?}", zone = "Asia/Shanghai")
    fun refresh() {
        val funds = instrumentRepository.findWatchedByTypes(FUND_TYPES)
        if (funds.isEmpty()) {
            return
        }
        IsolatedCollection.forEachIsolated(
            logger = logger,
            items = funds,
            label = { fund -> "fund composition for ${fund.code}" },
        ) { fund ->
            // Storage is keyed by the fund's canonical id, which is what instrument.code holds.
            fundCompositionRefresher.refresh(fund.code)
        }
    }

    companion object {
        private val FUND_TYPES = listOf(InstrumentType.FUND, InstrumentType.ETF)
    }
}
