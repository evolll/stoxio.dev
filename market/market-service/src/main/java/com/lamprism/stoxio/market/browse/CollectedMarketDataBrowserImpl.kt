package com.lamprism.stoxio.market.browse

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import org.springframework.stereotype.Component

/**
 * Composes feature-owned collected data readers.
 *
 * @author RollW
 */
@Component
class CollectedMarketDataBrowserImpl(
    private val instrumentBrowser: CollectedMarketDataBrowser.Instruments,
    private val quoteBrowser: CollectedMarketDataBrowser.Quotes,
    private val newsBrowser: CollectedMarketDataBrowser.News,
    private val macroBrowser: CollectedMarketDataBrowser.Macro,
) : CollectedMarketDataBrowser {

    override fun instruments(pageRequest: PageRequest): Page<CollectedInstrument> {
        return instrumentBrowser.browse(pageRequest)
    }

    override fun quotes(pageRequest: PageRequest): Page<CollectedQuoteSnapshot> {
        return quoteBrowser.browse(pageRequest)
    }

    override fun news(pageRequest: PageRequest): Page<CollectedNewsArticle> {
        return newsBrowser.browse(pageRequest)
    }

    override fun macro(pageRequest: PageRequest): Page<CollectedMacroData> {
        return macroBrowser.browse(pageRequest)
    }
}
