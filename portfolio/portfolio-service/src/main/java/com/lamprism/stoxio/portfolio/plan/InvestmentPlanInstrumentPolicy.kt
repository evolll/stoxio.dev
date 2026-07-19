package com.lamprism.stoxio.portfolio.plan

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import org.springframework.stereotype.Component

/**
 * Defines the asset classes supported by the first investment plan implementation.
 *
 * @author RollW
 */
@Component
class InvestmentPlanInstrumentPolicy {

    fun requireSupported(instrumentId: InstrumentId) {
        if (instrumentId.type !in SUPPORTED_TYPES) {
            throw StoxioException(PortfolioErrorCode.ERROR_UNSUPPORTED_INVESTMENT_PLAN_INSTRUMENT)
        }
    }

    companion object {
        private val SUPPORTED_TYPES = setOf(
            InstrumentType.FUND,
            InstrumentType.STOCK,
            InstrumentType.ETF,
            InstrumentType.BOND,
        )
    }
}
