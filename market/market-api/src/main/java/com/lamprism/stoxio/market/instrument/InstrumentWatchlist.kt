package com.lamprism.stoxio.market.instrument

import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentId

/**
 * Manages the global instrument watchlist (instruments the system tracks for data collection).
 * Distinct from the per-user portfolio watchlist in the portfolio module.
 *
 * @author RollW
 */
interface InstrumentWatchlist {

    /**
     * Returns all instruments currently watched for scheduled collection.
     */
    fun listAll(): List<Instrument>

    /**
     * Adds an instrument to the watchlist. If the instrument already exists, returns the existing
     * entry without modification.
     */
    fun add(instrument: Instrument): Instrument

    /**
     * Marks the instrument with canonical [instrumentId] as watched so the scheduler collects it,
     * creating the row from the id (which carries type and region) and [name] when it is not yet
     * stored. Used when a position is opened: a held instrument must be collected even if the user
     * never added it explicitly. Idempotent and never downgrades an already watched row.
     */
    fun markWatched(instrumentId: InstrumentId, name: String)

    /**
     * Lands discovered instruments into storage without watching them, so search and resolve can be
     * served from the database and work offline. Existing rows are left untouched (a watched row is
     * never downgraded); only instruments not yet stored are inserted with watched = false.
     */
    fun landDiscovered(instruments: List<Instrument>)

    /**
     * Unwatches an instrument by canonical id while preserving its catalog row. No-op if the
     * instrument is not watched.
     */
    fun remove(instrumentId: InstrumentId)
}
