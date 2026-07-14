package com.lamprism.stoxio.recommendation.pool

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.instrument.InstrumentRecallCandidate
import com.lamprism.stoxio.market.instrument.InstrumentRecallCriterion
import com.lamprism.stoxio.market.instrument.InstrumentRecallQuery
import com.lamprism.stoxio.recommendation.RecommendationRecallReason
import com.lamprism.stoxio.recommendation.RecommendationRecallType
import org.springframework.stereotype.Component

/**
 * Merges broad-index membership and horizon-specific fund rankings into bounded work pools.
 *
 * @author RollW
 */
@Component
class RecommendationPoolBuilderImpl(
    private val instrumentRecallQuery: InstrumentRecallQuery,
) : RecommendationPoolBuilder {

    override fun build(instrumentType: InstrumentType): List<RecommendationPoolCandidate> {
        require(instrumentType in SUPPORTED_TYPES) {
            "Unsupported recommendation instrument type: $instrumentType"
        }
        val pool = LinkedHashMap<String, RecommendationPoolCandidate>()
        for (criterion in criteria(instrumentType)) {
            val recalled = instrumentRecallQuery.recall(
                type = instrumentType,
                region = Region.CN,
                criterion = criterion,
                limit = recallLimit(instrumentType),
            )
            recalled.forEach { candidate -> merge(pool, candidate, instrumentType) }
        }
        return pool.values.take(maximumPoolSize(instrumentType))
    }

    private fun merge(
        pool: MutableMap<String, RecommendationPoolCandidate>,
        candidate: InstrumentRecallCandidate,
        instrumentType: InstrumentType,
    ) {
        val recallReason = RecommendationRecallReason(
            type = recallType(instrumentType),
            source = candidate.sourceName,
            sourceReference = candidate.sourceReference,
        )
        val key = candidate.instrumentId.canonical
        val existing = pool[key]
        pool[key] = if (existing == null) {
            RecommendationPoolCandidate(
                instrumentId = candidate.instrumentId,
                instrumentName = candidate.name,
                category = candidate.category,
                recallReasons = listOf(recallReason),
            )
        } else {
            existing.copy(
                category = existing.category ?: candidate.category,
                recallReasons = (existing.recallReasons + recallReason).distinct(),
            )
        }
    }

    private fun criteria(instrumentType: InstrumentType): List<InstrumentRecallCriterion> {
        if (instrumentType == InstrumentType.STOCK) {
            return listOf(InstrumentRecallCriterion.BROAD_INDEX_CONSTITUENT)
        }
        return listOf(
            InstrumentRecallCriterion.THREE_MONTH_RETURN,
            InstrumentRecallCriterion.ONE_YEAR_RETURN,
            InstrumentRecallCriterion.THREE_YEAR_RETURN,
        )
    }

    private fun recallLimit(instrumentType: InstrumentType): Int = when (instrumentType) {
        InstrumentType.STOCK -> STOCK_POOL_SIZE
        InstrumentType.ETF -> ETF_RECALL_SIZE_PER_HORIZON
        InstrumentType.FUND -> FUND_RECALL_SIZE_PER_HORIZON
        else -> error("Unsupported recommendation instrument type: $instrumentType")
    }

    private fun maximumPoolSize(instrumentType: InstrumentType): Int = when (instrumentType) {
        InstrumentType.STOCK -> STOCK_POOL_SIZE
        InstrumentType.ETF -> ETF_POOL_SIZE
        InstrumentType.FUND -> FUND_POOL_SIZE
        else -> error("Unsupported recommendation instrument type: $instrumentType")
    }

    private fun recallType(instrumentType: InstrumentType): RecommendationRecallType = when (instrumentType) {
        InstrumentType.STOCK -> RecommendationRecallType.INDEX_CONSTITUENT
        InstrumentType.ETF -> RecommendationRecallType.ETF_RANKING
        InstrumentType.FUND -> RecommendationRecallType.FUND_RANKING
        else -> error("Unsupported recommendation instrument type: $instrumentType")
    }

    companion object {
        private const val STOCK_POOL_SIZE = 1_800
        private const val ETF_RECALL_SIZE_PER_HORIZON = 100
        private const val FUND_RECALL_SIZE_PER_HORIZON = 50
        private const val ETF_POOL_SIZE = 300
        private const val FUND_POOL_SIZE = 150
        private val SUPPORTED_TYPES = setOf(InstrumentType.STOCK, InstrumentType.ETF, InstrumentType.FUND)
    }
}
