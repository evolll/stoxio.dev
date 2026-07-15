package com.lamprism.stoxio.market.board.collector.sina

import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog
import com.lamprism.stoxio.market.board.collector.sws.Sws2021IndustryCatalog
import com.lamprism.stoxio.market.board.sync.BoardCompositionAssembler
import com.lamprism.stoxio.market.board.sync.BoardCompositionObservation
import com.lamprism.stoxio.market.board.sync.BoardCompositionSource
import com.lamprism.stoxio.market.board.sync.SwsIndustryConstituents
import com.lamprism.stoxio.market.composition.CompositionQuality
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Complete canonical board membership fallback from Sina's Shenwan industry nodes.
 *
 * @author RollW
 */
@Component
@Order(20)
class SinaBoardCompositionSource(
    private val client: SinaBoardClient,
    private val assembler: BoardCompositionAssembler,
    objectMapper: ObjectMapper,
) : BoardCompositionSource {

    private val parser = SinaBoardParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override val provider: String get() = BoardClassificationCatalog.SINA_PROVIDER

    override val quality: CompositionQuality get() = CompositionQuality.FALLBACK

    override fun fetch(): List<BoardCompositionObservation> {
        val classifications = Sws2021IndustryCatalog.industries().map { industry ->
            val body = client.getNodeData(industry.sinaNodeCode, FIRST_PAGE, PAGE_SIZE)
            val stockCodes = parser.parseStockCodes(body)
            check(stockCodes.isNotEmpty()) {
                "Sina returned no constituents for industry ${industry.code}."
            }
            SwsIndustryConstituents(industry.code, stockCodes)
        }
        return assembler.assemble(classifications)
    }

    companion object {
        private const val SOURCE_NAME = "sina-board-composition"
        private const val FIRST_PAGE = 1
        private const val PAGE_SIZE = 5_000
    }
}
