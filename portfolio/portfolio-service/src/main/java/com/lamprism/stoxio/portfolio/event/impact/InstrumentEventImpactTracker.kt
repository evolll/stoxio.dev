package com.lamprism.stoxio.portfolio.event.impact

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.InstrumentEvent
import java.util.HashMap
import java.util.LinkedHashMap
import org.springframework.stereotype.Component

/**
 * Bounds duplicate impact work within one application process without becoming source of truth.
 *
 * @author RollW
 */
@Component
class InstrumentEventImpactTracker {

    private val monitor = Any()
    private val processedMarkers = LinkedHashMap<String, Marker>()
    private val statesByInstrument = HashMap<String, InstrumentState>()
    private var nextGeneration = 0L

    fun shouldProcess(event: InstrumentEvent): Boolean = synchronized(monitor) {
        processedMarkers[event.id]?.event != event
    }

    fun generationOf(instrumentId: InstrumentId): Long = synchronized(monitor) {
        stateFor(instrumentId.canonical).generation
    }

    fun markProcessed(event: InstrumentEvent, generation: Long) {
        synchronized(monitor) {
            val instrumentId = event.instrumentId.canonical
            val state = statesByInstrument[instrumentId] ?: return
            if (state.generation != generation) {
                return
            }
            val marker = Marker(event, instrumentId)
            val previous = processedMarkers.remove(event.id)
            if (previous != null && previous.instrumentId != instrumentId) {
                removeEventId(previous.instrumentId, event.id)
            }
            processedMarkers[event.id] = marker
            state.eventIds.add(event.id)
            trim()
        }
    }

    fun release(instrumentId: InstrumentId, generation: Long) {
        synchronized(monitor) {
            val canonical = instrumentId.canonical
            val state = statesByInstrument[canonical] ?: return
            if (state.generation == generation && state.eventIds.isEmpty()) {
                statesByInstrument.remove(canonical)
            }
        }
    }

    fun invalidateInstrument(instrumentId: InstrumentId) {
        synchronized(monitor) {
            val state = statesByInstrument.remove(instrumentId.canonical) ?: return
            for (eventId in state.eventIds) {
                processedMarkers.remove(eventId)
            }
        }
    }

    private fun stateFor(instrumentId: String): InstrumentState {
        return statesByInstrument.getOrPut(instrumentId) {
            nextGeneration++
            InstrumentState(nextGeneration)
        }
    }

    private fun removeEventId(instrumentId: String, eventId: String) {
        val state = statesByInstrument[instrumentId] ?: return
        state.eventIds.remove(eventId)
        if (state.eventIds.isEmpty()) {
            statesByInstrument.remove(instrumentId)
        }
    }

    private fun trim() {
        while (processedMarkers.size > MAX_TRACKED_EVENTS) {
            val iterator = processedMarkers.entries.iterator()
            if (!iterator.hasNext()) {
                return
            }
            val entry = iterator.next()
            iterator.remove()
            removeEventId(entry.value.instrumentId, entry.key)
        }
    }

    private data class Marker(
        val event: InstrumentEvent,
        val instrumentId: String,
    )

    private class InstrumentState(
        val generation: Long,
    ) {
        val eventIds = HashSet<String>()
    }

    companion object {
        private const val MAX_TRACKED_EVENTS = 10_000
    }
}
