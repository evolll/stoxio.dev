package com.lamprism.stoxio.portfolio.event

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
    private val dueInstrumentEventQuery: DueInstrumentEventQuery,
    private val instrumentEventImpactRecorder: InstrumentEventImpactRecorder,
    private val clock: Clock,
) {

    @Scheduled(cron = "0 20 7 * * ?", zone = "Asia/Shanghai")
    fun recordDueImpacts() {
        val today = clock.instant().atZone(ZoneOffset.UTC).toLocalDate()
        val events = dueInstrumentEventQuery.dueOnOrBefore(today)
        for (event in events) {
            instrumentEventImpactRecorder.recordImpacts(event)
        }
    }
}
