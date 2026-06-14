package com.lamprism.stoxio.server.web.controller.admin.model

import java.time.LocalDate
import java.time.OffsetDateTime

/**
 * Data-freshness view for the admin collection panel: when the newest stored quote, news item and
 * macro data were observed. A null field means nothing of that kind has been collected yet.
 *
 * @author RollW
 */
data class CollectionStatusView(
    val lastQuoteTime: OffsetDateTime?,
    val lastNewsTime: OffsetDateTime?,
    val lastMacroTime: LocalDate?,
)
