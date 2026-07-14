package com.lamprism.stoxio.market

import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.market.instrument.InstrumentCatalogStatus
import java.time.Instant

/**
 * A unified financial instrument model.
 *
 * @param code the market code (upstream ticker), e.g. "600519", "AAPL", "00700"
 * @param name human-readable name
 * @param type the asset class
 * @param region the market region
 *
 * @author RollW
 */
data class Instrument(
    val code: String,
    val name: String,
    val type: InstrumentType,
    val region: Region,
    val catalogStatus: InstrumentCatalogStatus = InstrumentCatalogStatus.ACTIVE,
    val lastCatalogedAt: Instant? = null,
) {

    /**
     * Canonical id in TYPE.REGION.code format, e.g. "STOCK.CN.600519".
     */
    val id: String get() = "${type.name}.${region.name}.$code"

    /**
     * The ISO 4217 currency this instrument trades in, derived from [type] and [region] via
     * [InstrumentCurrency]. Not stored as a column; region makes it fully deterministic.
     */
    val currency: String get() = InstrumentCurrency.of(type, region)
}
