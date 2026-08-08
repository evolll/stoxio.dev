package com.lamprism.stoxio.market.board.collector.impl

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.collector.BoardDailyClose
import com.lamprism.stoxio.market.board.collector.BoardDailyCloseCollector
import com.lamprism.stoxio.market.board.collector.BoardDailyCloseTarget
import com.lamprism.stoxio.market.board.collector.BoardMembershipProviderPolicy
import com.lamprism.stoxio.market.board.persistence.BoardDailyRepository
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.persistence.CandleEntity
import com.lamprism.stoxio.market.candle.persistence.CandleRepository
import com.lamprism.stoxio.market.composition.CompositionArchive
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionType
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
    private val compositionArchive: CompositionArchive,
    private val candleRepository: CandleRepository,
    private val boardDailyRepository: BoardDailyRepository,
) : BoardDailyCloseCollector {

    override val provider: String get() = PROVIDER

    override fun fetch(board: BoardDailyCloseTarget, date: LocalDate): BoardDailyClose? {
        val members = membersOf(board.id)
        if (members.size < MIN_CONSTITUENT_COUNT) {
            return null
        }
        val currentByCode = candleRepository.findByCodesAndDateRange(
            codes = members,
            start = date,
            end = date,
            adjustmentBasis = CandleAdjustmentBasis.FORWARD_ADJUSTED,
        ).associateBy { candle -> candle.code }
        val previousByCode = latestByCode(
            candleRepository.findByCodesAndDateRange(
                codes = members,
                start = date.minusDays(LOOKBACK_DAYS),
                end = date.minusDays(1),
                adjustmentBasis = CandleAdjustmentBasis.FORWARD_ADJUSTED,
            ),
        )
        val moves = members.mapNotNull { id -> changePercentOf(id, currentByCode, previousByCode) }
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
            currency = currencyOf(board.region),
            quality = ESTIMATED_QUALITY,
            coverage = moves.size.toDouble() / members.size.toDouble(),
        )
    }

    private fun membersOf(boardId: String): List<InstrumentId> {
        val members = LinkedHashSet<InstrumentId>()
        val compositions = compositionArchive.compositions(
            ownerType = CompositionOwnerType.BOARD,
            ownerId = boardId,
            type = CompositionType.BOARD_MEMBER,
        )
        for (composition in compositions) {
            if (composition.provider !in BoardMembershipProviderPolicy.canonicalProviders()) {
                continue
            }
            for (constituent in composition.constituents) {
                val id = runCatching { InstrumentId.parse(constituent.instrumentId) }.getOrNull()
                    ?: continue
                if (id.type == InstrumentType.STOCK) {
                    members.add(id)
                }
            }
        }
        return members.toList()
    }

    private fun changePercentOf(
        id: InstrumentId,
        currentByCode: Map<InstrumentId, CandleEntity>,
        previousByCode: Map<InstrumentId, CandleEntity>,
    ): Double? {
        val current = currentByCode[id] ?: return null
        val previous = previousByCode[id] ?: return null
        if (previous.close.signum() == 0) {
            return null
        }
        return current.close.subtract(previous.close)
            .multiply(PERCENT_SCALE)
            .divide(previous.close, PERCENT_DIVIDE_SCALE, RoundingMode.HALF_UP)
            .toDouble()
    }

    private fun latestByCode(candles: List<CandleEntity>): Map<InstrumentId, CandleEntity> {
        val latestByCode = LinkedHashMap<InstrumentId, CandleEntity>()
        for (candle in candles) {
            latestByCode[candle.code] = candle
        }
        return latestByCode
    }

    private fun previousBoardClose(boardId: String, date: LocalDate): BigDecimal {
        return boardDailyRepository.findLatestBefore(boardId, date)
            ?.closeValue
            ?: DEFAULT_BASE_VALUE
    }

    private fun percentRatio(changePercent: Double): BigDecimal {
        return BigDecimal.valueOf(changePercent).divide(PERCENT_SCALE, PERCENT_DIVIDE_SCALE, RoundingMode.HALF_UP)
    }

    private fun currencyOf(region: Region): String =
        when (region) {
            Region.CN -> "CNY"
            Region.US -> "USD"
            Region.HK -> "HKD"
            Region.GLOBAL -> "USD"
        }

    companion object {
        private const val PROVIDER = "constituent-board-estimate"
        private const val ESTIMATED_QUALITY = "ESTIMATED"
        private const val LOOKBACK_DAYS = 14L
        private const val MIN_CONSTITUENT_COUNT = 3
        private const val VALUE_SCALE = 6
        private const val PERCENT_DIVIDE_SCALE = 10
        private val PERCENT_SCALE = BigDecimal.valueOf(100)
        private val DEFAULT_BASE_VALUE = BigDecimal.valueOf(1000)
    }
}
