package com.lamprism.stoxio.market.corporate.collector

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.corporate.CorporateAction
import com.lamprism.stoxio.market.corporate.CorporateActionFeed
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

    override fun fetchCorporateActions(
        id: InstrumentId,
        fromDate: LocalDate?,
    ): List<CorporateAction> {
        val result = LinkedHashMap<String, CorporateAction>()
        val collectors = registry.collectors(id.type, id.region)
        for (collector in collectors) {
            val actions = runCatching {
                collector.fetchCorporateActions(id, fromDate)
            }.onFailure { cause ->
                log.info(
                    "Corporate action source {} skipped for {}: {}",
                    collector.sourceName,
                    id.canonical,
                    cause.message,
                )
            }.getOrDefault(emptyList())
            for (action in actions) {
                result["${action.source}:${action.sourceEventKey}"] = action
            }
        }
        return result.values.sortedWith(compareBy<CorporateAction> { it.effectiveDate }.thenBy { it.sourceEventKey })
    }
}
