package com.lamprism.stoxio.portfolio.trade

import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/**
 * Periodically retries pending trade settlement after delayed NAV or FX data becomes available.
 *
 * @author RollW
 */
@Component
class PendingTradeSettlementScheduler(
    private val pendingTradeSettler: PendingTradeSettler,
) {
    private val logger = LoggerFactory.getLogger(PendingTradeSettlementScheduler::class.java)

    @Scheduled(cron = "0 0/30 15-23 * * ?", zone = "Asia/Shanghai")
    fun settlePending() {
        val settled = pendingTradeSettler.settlePending(BATCH_SIZE)
        if (settled > 0) {
            logger.info("Settled {} pending trades", settled)
        }
    }

    companion object {
        private const val BATCH_SIZE = 100
    }
}
