package com.lamprism.stoxio.market.instrument.recall

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.instrument.InstrumentRecallCandidate
import com.lamprism.stoxio.market.instrument.InstrumentRecallCriterion

/**
 * One concrete bounded upstream ranking source.
 *
 * @author RollW
 */
interface InstrumentRecallSource {
    val sourceName: String

    fun supports(
        type: InstrumentType,
        region: Region,
        criterion: InstrumentRecallCriterion,
    ): Boolean

    fun recall(
        type: InstrumentType,
        region: Region,
        criterion: InstrumentRecallCriterion,
        limit: Int,
    ): List<InstrumentRecallCandidate>
}
