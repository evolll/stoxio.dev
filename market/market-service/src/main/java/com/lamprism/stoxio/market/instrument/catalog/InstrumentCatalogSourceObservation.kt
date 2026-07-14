package com.lamprism.stoxio.market.instrument.catalog

import com.lamprism.stoxio.market.instrument.InstrumentCatalogDetails
import java.time.Instant

/**
 * Latest observation and consecutive misses for one catalog source.
 *
 * @author RollW
 */
data class InstrumentCatalogSourceObservation(
    val source: String = "",
    val state: InstrumentCatalogObservationState = InstrumentCatalogObservationState.PRESENT,
    val observedAt: Instant = Instant.EPOCH,
    val consecutiveMisses: Int = 0,
    val details: InstrumentCatalogDetails = InstrumentCatalogDetails(),
)
