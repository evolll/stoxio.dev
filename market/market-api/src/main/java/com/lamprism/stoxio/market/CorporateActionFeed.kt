package com.lamprism.stoxio.market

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
