package com.lamprism.stoxio.market.corporate

import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate

/**
 * Aggregated read source for corporate actions.
 *
 * @author RollW
 */
interface CorporateActionFeed {

    fun fetchCorporateActionsWithStatus(
        id: InstrumentId,
        fromDate: LocalDate?,
    ): CorporateActionFeedResult

    fun fetchCorporateActions(
        id: InstrumentId,
        fromDate: LocalDate?,
    ): List<CorporateAction> = fetchCorporateActionsWithStatus(id, fromDate).actions
}
