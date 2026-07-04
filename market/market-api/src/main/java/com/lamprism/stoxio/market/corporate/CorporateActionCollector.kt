package com.lamprism.stoxio.market.corporate

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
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
