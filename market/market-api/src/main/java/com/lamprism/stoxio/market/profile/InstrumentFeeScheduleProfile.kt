package com.lamprism.stoxio.market.profile

/**
 * Profile payload for instrument fee schedules.
 *
 * @author RollW
 */
data class InstrumentFeeScheduleProfile(
    val schedule: InstrumentFeeSchedule,
) : InstrumentProfilePayload {
    override val profileType: InstrumentProfileType = InstrumentProfileType.FEE_SCHEDULE
}
