package com.lamprism.stoxio.network.defense

import org.springframework.stereotype.Component

/**
 * Aggregates every registered [SiteDefense] bean and selects by host or source name.
 *
 * @author RollW
 */
@Component
class SiteDefenseRegistry(
    defenses: List<SiteDefense>,
) {

    private val orderedDefenses = defenses.sortedBy { defense -> defense.priority() }

    fun matching(host: String): List<SiteDefense> =
        orderedDefenses.filter { defense -> defense.supports(host) }

    fun first(host: String): SiteDefense =
        matching(host).firstOrNull() ?: NoopSiteDefense

    fun firstForSource(sourceName: String): SiteDefense =
        orderedDefenses.firstOrNull { defense -> defense.supportsSource(sourceName) } ?: NoopSiteDefense

    fun matchingSource(sourceName: String): List<SiteDefense> =
        orderedDefenses.filter { defense -> defense.supportsSource(sourceName) }
}
