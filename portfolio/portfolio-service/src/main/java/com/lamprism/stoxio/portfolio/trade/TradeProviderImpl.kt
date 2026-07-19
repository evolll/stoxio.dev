package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.trade.persistence.TradeRepository
import java.math.BigDecimal
import java.time.OffsetDateTime
import org.springframework.stereotype.Service

/**
 * Repository-backed trade provider.
 *
 * @author RollW
 */
@Service
class TradeProviderImpl(
    private val tradeRepository: TradeRepository,
    private val tradePlacementPreparer: TradePlacementPreparer,
    private val tradeStateWriter: TradeStateWriter,
    private val instrumentWatchCollector: InstrumentWatchCollector,
) : TradeProvider {

    override fun place(
        userId: Long,
        instrumentId: InstrumentId,
        amount: Money,
        tradedAt: OffsetDateTime,
        manualPrice: BigDecimal?,
        quantity: BigDecimal?,
        feeDetail: FeeDetail?,
        totalFee: Money?,
    ): Trade {
        val trade = tradeStateWriter.write(
            tradePlacementPreparer.prepare(
                TradePlacementRequest(
                    userId = userId,
                    instrumentId = instrumentId,
                    amount = amount,
                    tradedAt = tradedAt,
                    manualPrice = manualPrice,
                    quantity = quantity,
                    feeDetail = feeDetail,
                    totalFee = totalFee,
                ),
            ),
        )
        if (trade.side == TradeSide.BUY && trade.status == TradeStatus.SETTLED) {
            instrumentWatchCollector.collect(instrumentId)
        }
        return trade
    }

    override fun get(userId: Long, tradeId: String): Trade {
        val entity = tradeRepository.findByResourceIdAndUserId(tradeId, userId)
            ?: throw StoxioException(PortfolioErrorCode.ERROR_TRADE_NOT_FOUND)
        return entity.toTrade()
    }

    override fun list(
        userId: Long,
        instrumentId: InstrumentId?,
        side: TradeSide?,
        status: TradeStatus?,
        startTime: OffsetDateTime?,
        endTime: OffsetDateTime?,
        limit: Int?,
    ): List<Trade> {
        return tradeRepository.findByUserId(
            userId = userId,
            instrumentId = instrumentId,
            side = side,
            status = status,
            startTime = startTime,
            endTime = endTime,
            limit = limit,
        ).map { it.toTrade() }
    }

    override fun page(
        userId: Long,
        pageRequest: PageRequest,
        instrumentId: InstrumentId?,
        side: TradeSide?,
        status: TradeStatus?,
        startTime: OffsetDateTime?,
        endTime: OffsetDateTime?,
    ): Page<Trade> {
        return tradeRepository.findByUserId(
            userId = userId,
            pageRequest = pageRequest,
            instrumentId = instrumentId,
            side = side,
            status = status,
            startTime = startTime,
            endTime = endTime,
        ).map { it.toTrade() }
    }
}
