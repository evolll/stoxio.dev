package com.lamprism.stoxio.market

/**
 * A unified financial instrument model.
 *
 * @param code the market code (upstream ticker), e.g. "600519", "AAPL", "00700"
 * @param name human-readable name
 * @param type the instrument type
 * @param currency ISO 4217 currency code this instrument trades in
 * @param meta type-specific metadata
 *
 * @author RollW
 */
data class Instrument(
    val code: String,
    val name: String,
    val type: InstrumentType,
    val currency: String? = null,
    val meta: Map<String, String> = emptyMap(),
) {

    /**
     * Canonical id in TYPE.code format, e.g. "STOCK_CN.600519".
     */
    val id: String get() = "${type.name}.$code"
}
