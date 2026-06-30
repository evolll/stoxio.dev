package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
import java.time.OffsetDateTime

/**
 * Public trade entry and read boundary.
 *
 * @author RollW
 */
interface TradeProvider {
    fun place(
        userId: Long,
        instrumentId: InstrumentId,
        amount: Money,
        tradedAt: OffsetDateTime,
        manualPrice: BigDecimal? = null,
        quantity: BigDecimal? = null,
        feeDetail: FeeDetail? = null,
        totalFee: Money? = null,
    ): Trade

    fun get(userId: Long, tradeId: String): Trade

    fun list(
        userId: Long,
        instrumentId: InstrumentId? = null,
        side: TradeSide? = null,
        status: TradeStatus? = null,
        startTime: OffsetDateTime? = null,
        endTime: OffsetDateTime? = null,
        limit: Int? = null,
    ): List<Trade>

    fun page(
        userId: Long,
        pageRequest: PageRequest,
        instrumentId: InstrumentId? = null,
        side: TradeSide? = null,
        status: TradeStatus? = null,
        startTime: OffsetDateTime? = null,
        endTime: OffsetDateTime? = null,
    ): Page<Trade>
}
