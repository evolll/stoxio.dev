package com.lamprism.stoxio.market.fund.nav

import com.lamprism.stoxio.market.InstrumentId

/**
 * Reads the latest NAV snapshot for a fund from the configured upstream source.
 *
 * @author RollW
 */
interface FundNavReader {

    fun latest(id: InstrumentId): FundNavSnapshot?
}
