package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.portfolio.event.persistence.InstrumentEventRepository
import java.time.Clock
import java.time.ZoneOffset
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/**
 * Records impacts for instrument events whose effective date has arrived.
 *
 * @author RollW
 */
@Component
class InstrumentEventImpactJob(
    private val instrumentEventRepository: InstrumentEventRepository,
    private val instrumentEventImpactRecorder: InstrumentEventImpactRecorder,
    private val clock: Clock,
) {

    @Scheduled(cron = "0 20 7 * * ?", zone = "Asia/Shanghai")
    fun recordDueImpacts() {
        val today = clock.instant().atZone(ZoneOffset.UTC).toLocalDate()
        val events = instrumentEventRepository.findDueOnOrBefore(today).map { it.toInstrumentEvent() }
        for (event in events) {
            instrumentEventImpactRecorder.recordImpacts(event)
        }
    }
}
