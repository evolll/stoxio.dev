package com.lamprism.stoxio.market.facts

import com.lamprism.stoxio.common.Money
import java.math.BigDecimal

/**
 * Point-in-time valuation fields collected from one market source.
 *
 * @author RollW
 */
data class ValuationSnapshotPayload(
    override val source: String,
    override val sourceRevision: String? = null,
    val peTtm: BigDecimal? = null,
    val pb: BigDecimal? = null,
    val marketCapitalization: Money? = null,
    override val snapshotType: InstrumentSnapshotType = InstrumentSnapshotType.VALUATION,
) : InstrumentSnapshotPayload
