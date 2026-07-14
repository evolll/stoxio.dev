package com.lamprism.stoxio.market.instrument

import com.lamprism.stoxio.market.Instrument

/**
 * One source-provided catalog item and its lifecycle evidence.
 *
 * @author RollW
 */
data class InstrumentCatalogItem(
    val instrument: Instrument,
    val evidence: InstrumentCatalogEvidence = InstrumentCatalogEvidence.PRESENT,
    val details: InstrumentCatalogDetails = InstrumentCatalogDetails(),
)
