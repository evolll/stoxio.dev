package com.lamprism.stoxio.market

import java.time.LocalDate

/**
 * Upstream source of corporate actions such as dividends and splits.
 *
 * @author RollW
 */
interface CorporateActionCollector {

    val sourceName: String

    fun supportsCorporateActions(type: InstrumentType, region: Region): Boolean

    fun fetchCorporateActions(
        id: InstrumentId,
        fromDate: LocalDate?,
    ): List<CorporateAction>
}
