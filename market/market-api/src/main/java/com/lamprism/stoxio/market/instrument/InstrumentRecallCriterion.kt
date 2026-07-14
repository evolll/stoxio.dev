package com.lamprism.stoxio.market.instrument

/**
 * Bounded upstream ranking criteria used to recall a recommendation work pool.
 *
 * @author RollW
 */
enum class InstrumentRecallCriterion {
    BROAD_INDEX_CONSTITUENT,
    THREE_MONTH_RETURN,
    ONE_YEAR_RETURN,
    THREE_YEAR_RETURN,
}
