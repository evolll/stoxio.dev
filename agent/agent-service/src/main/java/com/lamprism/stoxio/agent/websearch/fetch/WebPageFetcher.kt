package com.lamprism.stoxio.agent.websearch.fetch

/**
 * Fetches readable text from one validated public web page.
 *
 * @author RollW
 */
interface WebPageFetcher {

    fun fetch(url: String, offset: Int, maxChars: Int): WebFetchedPage
}
