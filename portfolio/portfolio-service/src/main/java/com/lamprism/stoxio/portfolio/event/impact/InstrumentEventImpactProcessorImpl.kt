package com.lamprism.stoxio.portfolio.event.impact

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.InstrumentEvent
import com.lamprism.stoxio.portfolio.event.persistence.InstrumentEventRepository
import com.lamprism.stoxio.portfolio.event.source.DueInstrumentEventQuery
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * Applies current instrument events to portfolios and keeps in-process duplicate work bounded.
 *
 * @author RollW
 */
@Service
class InstrumentEventImpactProcessorImpl(
    private val dueInstrumentEventQuery: DueInstrumentEventQuery,
    private val instrumentEventRepository: InstrumentEventRepository,
    private val instrumentEventImpactRecorder: InstrumentEventImpactRecorder,
    private val instrumentEventImpactTracker: InstrumentEventImpactTracker,
) : InstrumentEventImpactProcessor {

    override fun process(event: InstrumentEvent, force: Boolean): Boolean {
        if (!force && !instrumentEventImpactTracker.shouldProcess(event)) {
            return false
        }
        val current = instrumentEventRepository.findByResourceId(event.id)?.toInstrumentEvent() ?: return false
        if (!force && !instrumentEventImpactTracker.shouldProcess(current)) {
            return false
        }
        val generation = instrumentEventImpactTracker.generationOf(current.instrumentId)
        try {
            instrumentEventImpactRecorder.recordImpacts(current)
            instrumentEventImpactTracker.markProcessed(current, generation)
            return true
        } catch (_: InstrumentEventImpactStaleException) {
            return false
        } finally {
            instrumentEventImpactTracker.release(current.instrumentId, generation)
        }
    }

    override fun processDueForInstrument(instrumentId: InstrumentId, date: LocalDate): Int {
        var after: InstrumentEvent? = null
        var processed = 0
        while (true) {
            val events = dueInstrumentEventQuery.dueBatchByInstrument(instrumentId, date, after, BATCH_SIZE)
            if (events.isEmpty()) {
                return processed
            }
            for (event in events) {
                if (process(event, force = true)) {
                    processed++
                }
            }
            if (events.size < BATCH_SIZE) {
                return processed
            }
            after = events.last()
        }
    }

    companion object {
        private const val BATCH_SIZE = 100
    }
}
