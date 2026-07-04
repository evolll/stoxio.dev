package com.lamprism.stoxio.market.instrument

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.market.browse.CollectedInstrument
import com.lamprism.stoxio.market.browse.CollectedMarketDataBrowser
import com.lamprism.stoxio.market.instrument.persistence.InstrumentRepository
import org.springframework.stereotype.Component
import org.springframework.data.domain.PageRequest as SpringPageRequest

/**
 * Browses stored instruments for the admin data console.
 *
 * @author RollW
 */
@Component
class CollectedInstrumentBrowserImpl(
    private val instrumentRepository: InstrumentRepository,
) : CollectedMarketDataBrowser.Instruments {

    override fun browse(pageRequest: PageRequest): Page<CollectedInstrument> {
        val page = instrumentRepository.findAllPaged(
            SpringPageRequest.of(pageRequest.page, pageRequest.size),
        )
        return Page(
            content = page.content.map { entity ->
                CollectedInstrument(
                    code = entity.code.canonical,
                    name = entity.name,
                    type = entity.type,
                    region = entity.region,
                    watched = entity.watched,
                )
            },
            page = page.number,
            size = page.size,
            total = page.totalElements,
        )
    }
}
