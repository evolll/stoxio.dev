package com.lamprism.stoxio.market.calendar

import com.lamprism.stoxio.market.Region
import java.time.LocalDate

/**
 * Answers whether a given date is a trading session for a market region, and what the most recent
 * session on or before a date was.
 *
 * Markets differ: the mainland China exchanges follow a published holiday calendar, while overseas
 * markets have no clean free holiday feed, so their sessions are inferred from a representative
 * index. The [Region] selects the market and therefore the source used; [Region.GLOBAL] (forex,
 * crypto, international futures) trades continuously so every day is a session.
 *
 * @author RollW
 */
interface TradingCalendar {

    /**
     * Whether [date] is a trading session in the market [region].
     */
    fun isTradingDay(region: Region, date: LocalDate): Boolean

    /**
     * Returns the latest trading session on or before [onOrBefore] in the market [region]. Falls back
     * to [onOrBefore] itself when no session can be determined, so callers always get a usable date.
     */
    fun lastTradingDay(region: Region, onOrBefore: LocalDate): LocalDate
}
