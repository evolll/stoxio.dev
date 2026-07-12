package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
import java.time.OffsetDateTime

/**
 * Input used to create a trade record before its market-data state is known.
 *
 * @author RollW
 */
data class TradeDraft(
    val userId: Long,
    val instrumentId: InstrumentId,
    val amount: Money,
    val tradedAt: OffsetDateTime,
    val feeDetail: FeeDetail?,
    val side: TradeSide,
    val quantity: BigDecimal?,
)
