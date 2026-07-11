package com.lamprism.stoxio.market.facts

import java.time.Instant

/**
 * One model-facing typed fact for an instrument.
 *
 * @author RollW
 */
interface InstrumentFact {
    val type: InstrumentSnapshotType
    val asOf: Instant
    val source: String
    val status: InstrumentFactStatus
    val warning: String?
}
