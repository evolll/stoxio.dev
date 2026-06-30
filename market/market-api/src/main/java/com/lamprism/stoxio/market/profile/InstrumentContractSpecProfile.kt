package com.lamprism.stoxio.market.profile

/**
 * Profile payload for instrument contract specifications.
 *
 * @author RollW
 */
data class InstrumentContractSpecProfile(
    val spec: InstrumentContractSpec,
) : InstrumentProfilePayload {
    override val profileType: InstrumentProfileType = InstrumentProfileType.CONTRACT_SPEC
}
