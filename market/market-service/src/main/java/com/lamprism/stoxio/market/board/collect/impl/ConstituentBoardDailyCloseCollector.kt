package com.lamprism.stoxio.market.board.collect.impl

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.board.collect.BoardDailyClose
import com.lamprism.stoxio.market.board.collect.BoardDailyCloseCollector
import com.lamprism.stoxio.market.board.persistence.BoardDailyRepository
import com.lamprism.stoxio.market.board.persistence.BoardEntity
import com.lamprism.stoxio.market.board.persistence.BoardMembershipRepository
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.persistence.CandleRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * Estimates board daily close from stored constituent daily candles.
 *
 * @author RollW
 */
@Service
@Order(90)
class ConstituentBoardDailyCloseCollector(
    private val membershipRepository: BoardMembershipRepository,
    private val candleRepository: CandleRepository,
    private val boardDailyRepository: BoardDailyRepository,
) : BoardDailyCloseCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun fetch(board: BoardEntity, date: LocalDate): BoardDailyClose? {
        val moves = membershipRepository.findByBoard(board.id)
            .map { it.instrumentId }
            .filter { it.type == InstrumentType.STOCK }
            .mapNotNull { changePercentOf(it, date) }
        if (moves.size < MIN_CONSTITUENT_COUNT) {
            return null
        }
        val changePercent = moves.average()
        val previousClose = previousBoardClose(board.id, date)
        val closeValue = previousClose.multiply(BigDecimal.ONE.add(percentRatio(changePercent)))
            .setScale(VALUE_SCALE, RoundingMode.HALF_UP)
        if (closeValue.signum() <= 0) {
            return null
        }
        return BoardDailyClose(
            closeValue = closeValue,
            changePercent = changePercent,
            currency = CNY,
        )
    }

    private fun changePercentOf(id: InstrumentId, date: LocalDate): Double? {
        val current = candleRepository.findByCodeAndDate(id, date, CandleAdjustmentBasis.FORWARD_ADJUSTED)
            ?: return null
        val previous = previousTradingCandle(id, date) ?: return null
        if (previous.close.signum() == 0) {
            return null
        }
        return current.close.subtract(previous.close)
            .multiply(PERCENT_SCALE)
            .divide(previous.close, PERCENT_DIVIDE_SCALE, RoundingMode.HALF_UP)
            .toDouble()
    }

    private fun previousTradingCandle(id: InstrumentId, date: LocalDate) =
        candleRepository.findByCodeAndDateRange(
            code = id,
            start = date.minusDays(LOOKBACK_DAYS),
            end = date.minusDays(1),
            adjustmentBasis = CandleAdjustmentBasis.FORWARD_ADJUSTED,
        ).lastOrNull()

    private fun previousBoardClose(boardId: String, date: LocalDate): BigDecimal {
        return boardDailyRepository.findLatestBefore(boardId, date)
            ?.closeValue
            ?: DEFAULT_BASE_VALUE
    }

    private fun percentRatio(changePercent: Double): BigDecimal {
        return BigDecimal.valueOf(changePercent).divide(PERCENT_SCALE, PERCENT_DIVIDE_SCALE, RoundingMode.HALF_UP)
    }

    companion object {
        private const val SOURCE_NAME = "constituent-board-estimate"
        private const val CNY = "CNY"
        private const val LOOKBACK_DAYS = 14L
        private const val MIN_CONSTITUENT_COUNT = 3
        private const val VALUE_SCALE = 6
        private const val PERCENT_DIVIDE_SCALE = 10
        private val PERCENT_SCALE = BigDecimal.valueOf(100)
        private val DEFAULT_BASE_VALUE = BigDecimal.valueOf(1000)
    }
}
