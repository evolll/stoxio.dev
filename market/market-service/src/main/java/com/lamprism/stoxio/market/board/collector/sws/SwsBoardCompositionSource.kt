package com.lamprism.stoxio.market.board.collector.sws

import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog
import com.lamprism.stoxio.market.board.sync.BoardCompositionAssembler
import com.lamprism.stoxio.market.board.sync.BoardCompositionObservation
import com.lamprism.stoxio.market.board.sync.BoardCompositionSource
import com.lamprism.stoxio.market.board.sync.SwsIndustryConstituents
import com.lamprism.stoxio.market.composition.CompositionQuality
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Complete canonical board memberships from official SWS component snapshots.
 *
 * @author RollW
 */
@Component
@Order(10)
class SwsBoardCompositionSource(
    private val client: SwsBoardClient,
    private val assembler: BoardCompositionAssembler,
    objectMapper: ObjectMapper,
) : BoardCompositionSource {

    private val parser = SwsBoardParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override val provider: String get() = BoardClassificationCatalog.SWS_PROVIDER

    override val quality: CompositionQuality get() = CompositionQuality.OFFICIAL

    override fun fetch(): List<BoardCompositionObservation> {
        val classifications = Sws2021IndustryCatalog.industries().map { industry ->
            val stockCodes = parser.parseStockCodes(client.getComponents(industry.code))
            check(stockCodes.isNotEmpty()) {
                "SWS returned no constituents for industry ${industry.code}."
            }
            SwsIndustryConstituents(industry.code, stockCodes)
        }
        return assembler.assemble(classifications)
    }

    companion object {
        private const val SOURCE_NAME = "sws-board-composition"
    }
}
