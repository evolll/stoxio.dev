package com.lamprism.stoxio.market.news

/**
 * Write-side API for persisting collected news into storage.
 *
 * Collection (scheduled or on-demand) and reads are separate concerns: [MarketNewsQuery] serves
 * stored data, while this seam stores freshly collected items. Extracting it lets both the scheduled
 * collector and the on-demand agent fallback persist through one idempotent path, so a body fetched
 * once during an on-demand lookup is stored rather than re-fetched on the next query.
 *
 * Persistence is idempotent by URL: an item whose URL is already stored is not duplicated. Items
 * without a URL cannot be persisted and are ignored.
 *
 * @author RollW
 */
interface NewsIngestion {

    /**
     * Persists [items] idempotently, linking each item's symbol when present. Returns the number of
     * newly stored items (excludes ones already present by URL).
     */
    fun ingest(items: List<MarketNews>): Int
}
