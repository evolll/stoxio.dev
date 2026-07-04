package com.lamprism.stoxio.market.corporate

import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate

/**
 * Aggregated read source for corporate actions.
 *
 * @author RollW
 */
interface CorporateActionFeed {

    fun fetchCorporateActions(
        id: InstrumentId,
        fromDate: LocalDate?,
    ): List<CorporateAction>
}
