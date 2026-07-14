package com.lamprism.stoxio.market.corporate.collector

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.corporate.CorporateAction
import com.lamprism.stoxio.market.corporate.CorporateActionFeed
import com.lamprism.stoxio.market.corporate.CorporateActionFeedResult
import com.lamprism.stoxio.market.corporate.CorporateActionFeedStatus
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Aggregates corporate actions from all configured upstream sources.
 *
 * @author RollW
 */
@Service
class CorporateActionFeedImpl(
    private val registry: CorporateActionCollectorRegistry,
) : CorporateActionFeed {

    private val log = LoggerFactory.getLogger(CorporateActionFeedImpl::class.java)

    override fun fetchCorporateActionsWithStatus(
        id: InstrumentId,
        fromDate: LocalDate?,
    ): CorporateActionFeedResult {
        val result = LinkedHashMap<String, CorporateAction>()
        val collectors = registry.collectors(id.type, id.region)
        var successfulSourceCount = 0
        for (collector in collectors) {
            val actions = try {
                collector.fetchCorporateActions(id, fromDate)
            } catch (cause: Exception) {
                log.info(
                    "Corporate action source {} skipped for {}: {}",
                    collector.sourceName,
                    id.canonical,
                    cause.message,
                )
                continue
            }
            successfulSourceCount += 1
            for (action in actions) {
                result["${action.source}:${action.sourceEventKey}"] = action
            }
        }
        val status = when {
            collectors.isEmpty() || successfulSourceCount == 0 -> CorporateActionFeedStatus.UNAVAILABLE
            successfulSourceCount < collectors.size -> CorporateActionFeedStatus.PARTIAL
            else -> CorporateActionFeedStatus.COMPLETE
        }
        return CorporateActionFeedResult(
            status = status,
            actions = result.values.sortedWith(
                compareBy<CorporateAction> { action -> action.effectiveDate }
                    .thenBy { action -> action.sourceEventKey },
            ),
            attemptedSourceCount = collectors.size,
            successfulSourceCount = successfulSourceCount,
        )
    }
}
