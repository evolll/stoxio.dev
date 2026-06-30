package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.profile.InstrumentFeeScheduleProfile
import com.lamprism.stoxio.market.profile.InstrumentProfileResolver
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * Resolves trade fee inputs into the canonical fee detail stored with the trade.
 *
 * @author RollW
 */
@Service
class TradeFeeDetailResolverImpl(
    private val instrumentProfileResolver: InstrumentProfileResolver,
    private val tradeFeeScheduleEstimator: TradeFeeScheduleEstimator,
) : TradeFeeDetailResolver {
    override fun resolve(
        instrumentId: InstrumentId,
        tradeDate: LocalDate,
        tradeAmount: Money,
        feeDetail: FeeDetail?,
        totalFee: Money?,
    ): FeeDetail? {
        if (feeDetail != null && feeDetail.lines.isNotEmpty()) {
            return feeDetail
        }
        if (totalFee == null) {
            return feeDetail
        }
        val splitLines = splitTotalFee(instrumentId, tradeDate, tradeAmount, totalFee)
        return FeeDetail(
            inclusion = feeDetail?.inclusion ?: FeeInclusion.EXCLUDED,
            lines = splitLines.ifEmpty { listOf(FeeLine(FeeType.TOTAL, totalFee)) },
        )
    }

    private fun splitTotalFee(
        instrumentId: InstrumentId,
        tradeDate: LocalDate,
        tradeAmount: Money,
        totalFee: Money,
    ): List<FeeLine> {
        val profile = instrumentProfileResolver.resolveEffective(
            instrumentId,
            InstrumentProfileType.FEE_SCHEDULE,
            tradeDate,
        ) ?: return emptyList()
        val payload = profile.payload as? InstrumentFeeScheduleProfile ?: return emptyList()
        return tradeFeeScheduleEstimator.split(totalFee, tradeAmount, payload.schedule)
    }
}
