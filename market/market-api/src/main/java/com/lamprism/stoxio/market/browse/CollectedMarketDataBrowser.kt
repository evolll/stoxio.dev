package com.lamprism.stoxio.market.browse

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest

/**
 * Read facade for browsing collected market data.
 *
 * @author RollW
 */
interface CollectedMarketDataBrowser {

    fun instruments(pageRequest: PageRequest): Page<CollectedInstrument>

    fun quotes(pageRequest: PageRequest): Page<CollectedQuoteSnapshot>

    fun news(pageRequest: PageRequest): Page<CollectedNewsArticle>

    fun macro(pageRequest: PageRequest): Page<CollectedMacroData>

    interface Instruments {

        fun browse(pageRequest: PageRequest): Page<CollectedInstrument>
    }

    interface Quotes {

        fun browse(pageRequest: PageRequest): Page<CollectedQuoteSnapshot>
    }

    interface News {

        fun browse(pageRequest: PageRequest): Page<CollectedNewsArticle>
    }

    interface Macro {

        fun browse(pageRequest: PageRequest): Page<CollectedMacroData>
    }
}
