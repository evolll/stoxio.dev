package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.profile.InstrumentFeeSchedule

/**
 * Estimates a fee split from an instrument fee schedule.
 *
 * @author RollW
 */
interface TradeFeeScheduleEstimator {
    fun split(totalFee: Money, tradeAmount: Money, schedule: InstrumentFeeSchedule): List<FeeLine>
}
