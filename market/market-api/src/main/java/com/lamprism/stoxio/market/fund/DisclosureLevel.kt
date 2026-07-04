package com.lamprism.stoxio.market.fund

import java.time.LocalDate

/**
 * How complete a fund's disclosed holdings are for a given reporting date.
 *
 * Chinese public funds disclose holdings on a fixed legal cadence, and the cadence determines the
 * completeness:
 *
 * - Quarterly reports (Q1 at March 31, Q3 at September 30) disclose only the top holdings (the ten
 *   largest by net value). They are the most timely but cover only part of the portfolio.
 * - The interim report (June 30) and annual report (December 31) disclose the full holding list, so
 *   their constituent weights sum to nearly the whole net value, but they lag by up to about half a
 *   year.
 *
 * The level is therefore a pure function of the reporting date's month, so it is derived on write
 * rather than stored as upstream metadata. It is persisted as a column anyway so the "latest full
 * disclosure" lookup stays a plain equality predicate (Specification + metamodel) instead of a
 * cross-database month extraction.
 *
 * @author RollW
 */
enum class DisclosureLevel {

    /** A quarterly report (Q1/Q3): only the top holdings are disclosed. Timely, partial coverage. */
    QUARTERLY,

    /** An interim or annual report (June 30 / December 31): the full holding list is disclosed. */
    INTERIM_ANNUAL;

    companion object {

        private const val JUNE = 6
        private const val DECEMBER = 12

        /**
         * Derives the disclosure level from a reporting date: the interim (June 30) and annual
         * (December 31) reports carry the full holdings, every other reporting date is a quarterly
         * top-holdings disclosure.
         */
        @JvmStatic
        fun of(reportDate: LocalDate): DisclosureLevel {
            return when (reportDate.monthValue) {
                JUNE, DECEMBER -> INTERIM_ANNUAL
                else -> QUARTERLY
            }
        }
    }
}
