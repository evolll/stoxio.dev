package com.lamprism.stoxio.server.service

import java.time.Instant
import java.time.LocalDate

/**
 * Composed data-freshness snapshot: when the newest stored quote, news item and macro data were
 * observed. A null field means nothing of that kind has been collected yet.
 *
 * @author RollW
 */
data class CollectionStatus(
    val lastQuoteTime: Instant?,
    val lastNewsTime: Instant?,
    val lastMacroTime: LocalDate?,
)
