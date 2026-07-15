package com.lamprism.stoxio.market.board.sync

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog
import com.lamprism.stoxio.market.board.collector.sws.Sws2021IndustryCatalog
import org.springframework.stereotype.Component

/**
 * Maps complete Shenwan industry memberships into the reviewed canonical board hierarchy.
 *
 * @author RollW
 */
@Component
class BoardCompositionAssembler(
    private val classificationCatalog: BoardClassificationCatalog,
) {

    fun assemble(classifications: List<SwsIndustryConstituents>): List<BoardCompositionObservation> {
        validateCoverage(classifications)
        val constituentsByBoard = LinkedHashMap<String, MutableSet<InstrumentId>>()
        for (classification in classifications) {
            val industry = classificationCatalog.boardByAlias(SWS_LEVEL_ONE_PROVIDER, classification.industryCode)
                ?: error("SWS industry ${classification.industryCode} has no reviewed board mapping.")
            val constituents = classification.stockCodes.mapTo(LinkedHashSet()) { code ->
                InstrumentId(InstrumentType.STOCK, Region.CN, code)
            }
            for (board in classificationCatalog.lineageOf(industry)) {
                constituentsByBoard.computeIfAbsent(board.code) { LinkedHashSet() }.addAll(constituents)
            }
        }
        return constituentsByBoard.entries.map { (boardCode, constituents) ->
            BoardCompositionObservation(
                canonicalBoardCode = boardCode,
                constituents = constituents.sortedBy(InstrumentId::canonical),
            )
        }
    }

    private fun validateCoverage(classifications: List<SwsIndustryConstituents>) {
        val expectedCodes = Sws2021IndustryCatalog.industries().map { industry -> industry.code }.toSet()
        val observedCodes = classifications.map { classification -> classification.industryCode }.toSet()
        require(observedCodes == expectedCodes) {
            "Board composition source must cover every reviewed SWS first-level industry exactly once."
        }
        require(classifications.size == observedCodes.size && classifications.all { it.stockCodes.isNotEmpty() }) {
            "Board composition source returned duplicate or empty industry memberships."
        }
    }

    companion object {
        private const val SWS_LEVEL_ONE_PROVIDER = "sws-2021-level1"
    }
}
