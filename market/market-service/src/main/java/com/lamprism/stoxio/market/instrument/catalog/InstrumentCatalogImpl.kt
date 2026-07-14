package com.lamprism.stoxio.market.instrument.catalog

import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.instrument.InstrumentCatalog
import com.lamprism.stoxio.market.instrument.persistence.InstrumentRepository
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Component

/**
 * Reads active catalog entries through the owning market persistence boundary.
 *
 * @author RollW
 */
@Component
class InstrumentCatalogImpl(
    private val instrumentRepository: InstrumentRepository,
) : InstrumentCatalog {

    override fun activeInstruments(
        type: InstrumentType,
        region: Region,
        page: Int,
        pageSize: Int,
    ): List<Instrument> {
        require(page >= 0) {
            "Catalog page must not be negative."
        }
        require(pageSize in 1..MAX_PAGE_SIZE) {
            "Catalog page size is out of range."
        }
        return instrumentRepository.findActiveCatalogPaged(type, region, PageRequest.of(page, pageSize))
            .content
            .map { entity -> entity.toInstrument() }
    }

    companion object {
        private const val MAX_PAGE_SIZE = 1_000
    }
}
