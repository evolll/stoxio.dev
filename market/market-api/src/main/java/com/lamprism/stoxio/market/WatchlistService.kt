package com.lamprism.stoxio.market

/**
 * Manages the global instrument watchlist (symbols the system tracks for data collection).
 * Distinct from the per-user portfolio watchlist in the portfolio module.
 *
 * @author RollW
 */
interface WatchlistService {

    /**
     * Returns all instruments currently in the watchlist.
     */
    fun listAll(): List<Instrument>

    /**
     * Adds an instrument to the watchlist. If the symbol already exists, returns the existing
     * entry without modification.
     */
    fun add(instrument: Instrument): Instrument

    /**
     * Marks the instrument with canonical [instrumentId] as watched so the scheduler collects it,
     * creating the row from [type] and [name] when it is not yet stored. Used when a position is
     * opened: a held instrument must be collected even if the user never added it explicitly.
     * Idempotent and never downgrades an already watched row.
     */
    fun markWatched(instrumentId: String, type: InstrumentType, name: String)

    /**
     * Lands discovered instruments into storage without watching them, so search and resolve can be
     * served from the database and work offline. Existing rows are left untouched (a watched row is
     * never downgraded); only instruments not yet stored are inserted with watched = false.
     */
    fun landDiscovered(instruments: List<Instrument>)

    /**
     * Removes an instrument from the watchlist by symbol. No-op if the symbol is not watched.
     */
    fun remove(symbol: String)
}
