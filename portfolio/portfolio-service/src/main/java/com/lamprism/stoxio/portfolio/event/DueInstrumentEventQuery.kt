package com.lamprism.stoxio.portfolio.event

import java.time.LocalDate

/**
 * Read model for instrument events ready to affect portfolios.
 *
 * @author RollW
 */
interface DueInstrumentEventQuery {
    fun dueOnOrBefore(date: LocalDate): List<InstrumentEvent>
}
