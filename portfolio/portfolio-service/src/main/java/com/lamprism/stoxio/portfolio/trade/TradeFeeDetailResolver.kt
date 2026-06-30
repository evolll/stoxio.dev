package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate

/**
 * Resolves trade fee inputs into the canonical fee detail stored with the trade.
 *
 * @author RollW
 */
interface TradeFeeDetailResolver {
    fun resolve(
        instrumentId: InstrumentId,
        tradeDate: LocalDate,
        tradeAmount: Money,
        feeDetail: FeeDetail?,
        totalFee: Money?,
    ): FeeDetail?
}
