package com.lamprism.stoxio.market.board.collector.sina

import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog
import com.lamprism.stoxio.market.board.collector.sws.Sws2021IndustryCatalog
import com.lamprism.stoxio.market.board.sync.BoardCompositionAssembler
import com.lamprism.stoxio.market.board.sync.BoardCompositionObservation
import com.lamprism.stoxio.market.board.sync.BoardCompositionSource
import com.lamprism.stoxio.market.board.sync.SwsIndustryConstituents
import com.lamprism.stoxio.market.composition.CompositionQuality
import com.lamprism.stoxio.network.health.SourceRequestContext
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
    private val classificationCatalog: BoardClassificationCatalog,
    objectMapper: ObjectMapper,
) : BoardCompositionSource {

    private val parser = SinaBoardParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override val provider: String get() = BoardClassificationCatalog.SINA_PROVIDER

    override val quality: CompositionQuality get() = CompositionQuality.FALLBACK

    override fun fetch(context: SourceRequestContext?): List<BoardCompositionObservation> {
        val nodes = parser.parseNodes(client.getNodes(context))
            .filter { node -> node.code.startsWith(SWS_LEVEL_ONE_PREFIX) }
        val classifications = Sws2021IndustryCatalog.industries().map { industry ->
            val node = findNode(industry, nodes)
            SwsIndustryConstituents(industry.code, fetchStockCodes(node, context))
        }
        return assembler.assemble(classifications)
    }

    private fun findNode(
        industry: Sws2021IndustryCatalog.Industry,
        nodes: List<SinaBoardNode>,
    ): SinaBoardNode {
        val canonicalBoard = classificationCatalog.boardByAlias(SWS_LEVEL_ONE_PROVIDER, industry.code)
            ?: error("SWS industry ${industry.code} has no canonical board mapping.")
        val candidates = nodes.filter { node -> canonicalBoardOf(node)?.code == canonicalBoard.code }
        return candidates.singleOrNull()
            ?: error("Sina must expose exactly one reviewed level-one node for ${industry.code}.")
    }

    private fun canonicalBoardOf(node: SinaBoardNode): BoardClassificationCatalog.BoardDefinition? =
        classificationCatalog.boardByDisplayName(node.name)
            ?: classificationCatalog.boardByAlias(
                BoardClassificationCatalog.CN_INDUSTRY_NAME_PROVIDER,
                node.name,
            )

    private fun fetchStockCodes(node: SinaBoardNode, context: SourceRequestContext?): Set<String> {
        val stockCodes = LinkedHashSet<String>()
        for (page in FIRST_PAGE..MAX_PAGES) {
            val pageCodes = parser.parseStockCodes(client.getNodeData(node.code, page, PAGE_SIZE, context))
            check(pageCodes.isNotEmpty() || page > FIRST_PAGE) {
                "Sina returned no constituents for node ${node.code}."
            }
            val added = stockCodes.addAll(pageCodes)
            check(added || pageCodes.size < PAGE_SIZE) {
                "Sina repeated a full constituent page for node ${node.code}."
            }
            if (pageCodes.size < PAGE_SIZE) {
                return stockCodes
            }
        }
        error("Sina constituent pagination exceeded $MAX_PAGES pages for node ${node.code}.")
    }

    companion object {
        private const val SOURCE_NAME = "sina-board-composition"
        private const val FIRST_PAGE = 1
        private const val PAGE_SIZE = 100
        private const val MAX_PAGES = 100
        private const val SWS_LEVEL_ONE_PREFIX = "sw1_"
        private const val SWS_LEVEL_ONE_PROVIDER = "sws-2021-level1"
    }
}
