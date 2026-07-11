package com.lamprism.stoxio.market.facts

import com.lamprism.stoxio.common.Money
import java.math.BigDecimal
import java.time.Instant

/**
 * Latest valuation facts for an instrument.
 *
 * @author RollW
 */
data class ValuationFact(
    override val asOf: Instant,
    override val source: String,
    val peTtm: BigDecimal?,
    val pb: BigDecimal?,
    val marketCapitalization: Money?,
    override val status: InstrumentFactStatus = InstrumentFactStatus.AVAILABLE,
    override val warning: String? = null,
    override val type: InstrumentSnapshotType = InstrumentSnapshotType.VALUATION,
) : InstrumentFact
