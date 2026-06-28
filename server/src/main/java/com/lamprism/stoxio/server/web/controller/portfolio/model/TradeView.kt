package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.portfolio.trade.FeeDetail
import com.lamprism.stoxio.portfolio.trade.Trade
import java.math.BigDecimal
import java.time.Instant
import java.time.OffsetDateTime

/**
 * Trade response view.
 *
 * @author RollW
 */
data class TradeView(
    val id: String,
    val instrumentId: String,
    val direction: String,
    val status: String,
    val amount: Money,
    val quantity: BigDecimal?,
    val price: Money?,
    val priceSource: String?,
    val feeDetail: FeeDetail?,
    val tradedAt: OffsetDateTime,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    companion object {
        fun from(trade: Trade): TradeView {
            return TradeView(
                id = trade.id,
                instrumentId = trade.instrumentId.canonical,
                direction = trade.side.name,
                status = trade.status.name,
                amount = trade.amount,
                quantity = trade.quantity,
                price = trade.price,
                priceSource = trade.priceSource?.name,
                feeDetail = trade.feeDetail,
                tradedAt = trade.tradedAt,
                createdAt = trade.createdAt,
                updatedAt = trade.updatedAt,
            )
        }
    }
}
