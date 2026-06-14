package com.lamprism.stoxio.market

import java.time.LocalDate

/**
 * Answers whether a given date is a trading session for the market an instrument belongs to, and
 * what the most recent session on or before a date was.
 *
 * Markets differ: the mainland China exchanges follow a published holiday calendar, while overseas
 * markets have no clean free holiday feed, so their sessions are inferred from a representative
 * index. The instrument [InstrumentType] selects the market and therefore the source used.
 *
 * @author RollW
 */
interface TradingCalendar {

    /**
     * Whether [date] is a trading session for the market that [type] belongs to.
     */
    fun isTradingDay(type: InstrumentType, date: LocalDate): Boolean

    /**
     * Returns the latest trading session on or before [onOrBefore] for the market [type] belongs to.
     * Falls back to [onOrBefore] itself when no session can be determined, so callers always get a
     * usable date.
     */
    fun lastTradingDay(type: InstrumentType, onOrBefore: LocalDate): LocalDate
}
