package com.lamprism.stoxio.server.service

import java.time.LocalDate
import java.time.OffsetDateTime

/**
 * Composed data-freshness snapshot: when the newest stored quote, news item and macro data were
 * observed. A null field means nothing of that kind has been collected yet.
 *
 * @author RollW
 */
data class CollectionStatus(
    val lastQuoteTime: OffsetDateTime?,
    val lastNewsTime: OffsetDateTime?,
    val lastMacroTime: LocalDate?,
)
