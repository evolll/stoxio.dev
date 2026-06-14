package com.lamprism.stoxio.market.schedule

import org.slf4j.Logger

/**
 * Shared skeleton for the scheduled collectors that fan out over a set of items.
 *
 * Each scheduler reads a collection (watched instruments, news categories, macro indicators) and
 * runs a collect-and-store action for every item. A single bad item (an unreachable upstream
 * source, a stale config entry) must not abort the whole batch and leave the rest stale, so each
 * action is wrapped so a failure is logged and skipped rather than propagated.
 *
 * This is a stateless helper rather than a bean because it needs no injected collaborators; the
 * caller supplies its own logger so warnings are attributed to the originating scheduler.
 *
 * @author RollW
 */
object IsolatedCollection {

    /**
     * Runs [action] for every item in [items], isolating failures per item.
     *
     * A failing item is logged through [logger] with the label produced by [label] and the run
     * continues with the next item.
     *
     * @param logger the originating scheduler's logger so warnings carry its class name
     * @param items the items to process on this run
     * @param label renders an item to a human-readable identifier for the warning message
     * @param action the per-item collect-and-store work
     */
    fun <T> forEachIsolated(
        logger: Logger,
        items: Iterable<T>,
        label: (T) -> String,
        action: (T) -> Unit,
    ) {
        items.forEach { item ->
            runCatching {
                action(item)
            }.onFailure { cause ->
                logger.warn("Failed to collect for {}", label(item), cause)
            }
        }
    }
}
