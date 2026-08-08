package com.lamprism.stoxio.market.board.collector.sws

import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog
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

    override fun fetch(context: SourceRequestContext?): List<BoardCompositionObservation> {
        val classifications = Sws2021IndustryCatalog.industries().map { industry ->
            fetchIndustry(industry, context)
        }
        return assembler.assemble(classifications)
    }

    private fun fetchIndustry(
        industry: Sws2021IndustryCatalog.Industry,
        context: SourceRequestContext?,
    ): SwsIndustryConstituents {
        var lastFailure: IllegalStateException? = null
        for (attempt in 1..MAX_FETCH_ATTEMPTS) {
            try {
                val body = client.getComponents(industry.code, context)
                val stockCodes = parser.parseStockCodes(body)
                if (stockCodes.isNotEmpty()) {
                    return SwsIndustryConstituents(industry.code, stockCodes)
                }
                lastFailure = IllegalStateException(
                    "SWS returned no constituents for industry ${industry.code} on attempt $attempt.",
                )
            } catch (cause: RuntimeException) {
                lastFailure = IllegalStateException(
                    "SWS returned an invalid response for industry ${industry.code} on attempt $attempt.",
                    cause,
                )
            }
        }
        throw lastFailure ?: IllegalStateException(
            "SWS returned no constituents for industry ${industry.code}.",
        )
    }

    companion object {
        private const val SOURCE_NAME = "sws-board-composition"
        private const val MAX_FETCH_ATTEMPTS = 2
    }
}
