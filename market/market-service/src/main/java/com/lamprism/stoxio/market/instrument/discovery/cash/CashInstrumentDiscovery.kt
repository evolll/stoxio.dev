package com.lamprism.stoxio.market.instrument.discovery.cash

import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.market.instrument.CashInstrument
import com.lamprism.stoxio.market.instrument.InstrumentDiscovery
import org.springframework.stereotype.Service

/**
 * Discovers supported cash instruments.
 *
 * @author RollW
 */
@Service("cashInstrumentDiscovery")
class CashInstrumentDiscovery : InstrumentDiscovery {

    override fun search(
        keyword: String,
        type: InstrumentType?,
        region: Region?,
        offset: Int,
        limit: Int,
    ): List<Instrument> {
        if (limit <= 0 || offset < 0) {
            return emptyList()
        }
        if (type != null && type != InstrumentType.CURRENCY) {
            return emptyList()
        }
        val normalized = keyword.trim()
        if (normalized.isEmpty()) {
            return emptyList()
        }
        return CASH_INSTRUMENTS
            .asSequence()
            .filter { region == null || it.region == region }
            .filter { matches(it, normalized) }
            .drop(offset)
            .take(limit)
            .toList()
    }

    private fun matches(instrument: Instrument, keyword: String): Boolean {
        return instrument.code.equals(keyword, ignoreCase = true) ||
                instrument.name.contains(keyword, ignoreCase = true) ||
                instrument.id.equals(keyword, ignoreCase = true)
    }

    companion object {
        private val CASH_INSTRUMENTS = Region.entries
            .filter { CashInstrument.supports(InstrumentType.CURRENCY, it) }
            .map { cash(it) }

        private fun cash(region: Region): Instrument {
            val currency = InstrumentCurrency.of(InstrumentType.CURRENCY, region)
            return Instrument(
                code = currency,
                name = currency,
                type = InstrumentType.CURRENCY,
                region = region,
            )
        }
    }
}
