package com.lamprism.stoxio.market.fund.collector

import com.lamprism.stoxio.market.composition.CompositionCompleteness
import java.time.LocalDate

/**
 * Maps public fund report dates to generic composition completeness.
 *
 * @author RollW
 */
object FundCompositionCompleteness {

    @JvmStatic
    fun of(reportDate: LocalDate): CompositionCompleteness {
        return when (reportDate.monthValue) {
            JUNE, DECEMBER -> CompositionCompleteness.FULL
            else -> CompositionCompleteness.PARTIAL
        }
    }

    private const val JUNE = 6
    private const val DECEMBER = 12
}
