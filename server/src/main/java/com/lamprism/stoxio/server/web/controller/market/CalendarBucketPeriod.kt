package com.lamprism.stoxio.server.web.controller.market

/**
 * Supported calendar aggregation periods.
 *
 * @author RollW
 */
enum class CalendarBucketPeriod {
    DAY,
    WEEK,
    MONTH,
    YEAR,
    ;

    companion object {

        fun parse(value: String): CalendarBucketPeriod =
            valueOf(value.trim().uppercase())
    }
}
