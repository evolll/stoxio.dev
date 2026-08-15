package com.lamprism.stoxio.agent.credit

import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/**
 * Reclaims abandoned authorizations without maintaining one timer per request.
 *
 * @author RollW
 */
@Component
class AiCreditReservationReaper(
    private val recovery: AiCreditReservationRecovery,
) {

    private val logger = LoggerFactory.getLogger(AiCreditReservationReaper::class.java)

    @Scheduled(fixedDelay = REAPER_INTERVAL_MILLIS)
    fun releaseExpired() {
        val released = recovery.releaseExpired(REAPER_BATCH_SIZE)
        if (released > 0) {
            logger.info("Released {} expired AI credit reservations", released)
        }
    }

    companion object {
        private const val REAPER_INTERVAL_MILLIS = 60_000L
        private const val REAPER_BATCH_SIZE = 100
    }
}
