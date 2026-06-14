package com.lamprism.stoxio.market

/**
 * Discovers available instruments from upstream sources. Used for browsing and searching the full
 * instrument catalog before the user adds them to the watchlist.
 *
 * @author RollW
 */
interface InstrumentDiscovery {

    /**
     * Searches for instruments matching [keyword] of the given [type], from the start of the result
     * set. Equivalent to [search] with an offset of 0.
     *
     * @param keyword search term matched against symbol and name
     * @param type instrument type to search within, null searches all types
     * @param limit max results to return
     * @return matching instruments, empty if none found or upstream is unavailable
     */
    fun search(keyword: String, type: InstrumentType?, limit: Int): List<Instrument> =
        search(keyword, type, 0, limit)

    /**
     * Searches for instruments matching [keyword] of the given [type], returning a window of the
     * ranked result set. This backs scroll/load-more paging: callers request successive windows by
     * advancing [offset] and stop once fewer than [limit] items come back.
     *
     * @param keyword search term matched against symbol and name
     * @param type instrument type to search within, null searches all types
     * @param offset number of leading results to skip
     * @param limit max results to return after the offset
     * @return matching instruments in the window, empty if none found or upstream is unavailable
     */
    fun search(keyword: String, type: InstrumentType?, offset: Int, limit: Int): List<Instrument>
}
