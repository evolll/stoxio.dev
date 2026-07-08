package com.lamprism.stoxio.market.news

import java.time.OffsetDateTime

/**
 * Optional narrowing constraints applied on top of a free-text news search.
 *
 * Every field is nullable so a caller can constrain on any subset: a null field means that
 * dimension is not filtered. Time bounds are inclusive when present.
 *
 * @param instrumentId restrict to news linked to this instrument id, or null for any instrument
 * @param category restrict to a single category, or null for any category
 * @param source restrict to one upstream source name, or null for any source
 * @param fromTime keep only items published at or after this instant, or null for no lower bound
 * @param toTime keep only items published at or before this instant, or null for no upper bound
 *
 * @author RollW
 */
data class NewsSearchFilter(
    val instrumentId: String? = null,
    val category: NewsCategory? = null,
    val source: String? = null,
    val fromTime: OffsetDateTime? = null,
    val toTime: OffsetDateTime? = null,
)
