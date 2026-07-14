package com.lamprism.stoxio.market.instrument

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region

/**
 * Bounded upstream recommendation recall. Confirmed instrument identities are registered in the
 * shared catalog, while ranking and recall state remain transient.
 *
 * @author RollW
 */
interface InstrumentRecallQuery {
    fun recall(
        type: InstrumentType,
        region: Region,
        criterion: InstrumentRecallCriterion,
        limit: Int,
    ): List<InstrumentRecallCandidate>
}
