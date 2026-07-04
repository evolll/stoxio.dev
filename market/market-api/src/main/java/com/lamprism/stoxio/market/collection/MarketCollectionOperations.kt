package com.lamprism.stoxio.market.collection

import java.time.Instant
import java.time.LocalDate

/**
 * Market data collection status and maintenance operations.
 *
 * @author RollW
 */
interface MarketCollectionOperations {

    fun status(): MarketCollectionStatus

    fun collect()

    interface Quotes {

        fun count(): Long

        fun latestTimestamp(): Instant?

        fun collect()
    }

    interface News {

        fun count(): Long

        fun latestPublishedAt(): Instant?

        fun collect()
    }

    interface Macro {

        fun latestTimestamp(): LocalDate?

        fun collect()
    }
}
