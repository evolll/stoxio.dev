package com.lamprism.stoxio.market

import com.lamprism.stoxio.common.StoxioException

/**
 * The unified, deterministic identifier for any financial instrument.
 *
 * An instrument is identified by three orthogonal parts: its [type] (asset class), its [region]
 * (market), and its market [code] (the upstream ticker, for example "00700", "600519", "AAPL" or
 * "USD-CNY"). They render to a single external core id through [canonical], for example
 * "STOCK.HK.00700".
 *
 * The identifier is deterministic: it can be derived from and parsed back to its three parts without
 * any database lookup. This matters because instruments cannot all be pre-stored, so an on-demand
 * query must be able to resolve the parts and route to the right collector on the fly. Parsing splits
 * on the FIRST TWO separators only — the leading two segments are dotless enum tokens and everything
 * after the second dot is the code verbatim — so a code that itself contains a dot is preserved.
 *
 * @param type the asset class, which together with [region] selects the collector and upstream routing
 * @param region the market region
 * @param code the market code (upstream ticker), kept verbatim so the canonical form is reversible
 *
 * @author RollW
 */
data class InstrumentId(
    val type: InstrumentType,
    val region: Region,
    val code: String,
) {

    /**
     * The single external core id, rendered as "TYPE.REGION.code", for example "STOCK.HK.00700".
     *
     * This is stable, parseable and used as the resource id exposed to callers and persisted as the
     * entity resource id.
     */
    val canonical: String
        get() = "${type.name}$SEPARATOR${region.name}$SEPARATOR$code"

    override fun toString(): String {
        return canonical
    }

    companion object {

        private const val SEPARATOR = "."

        /**
         * Parses a canonical instrument id such as "STOCK.HK.00700" back into an [InstrumentId].
         *
         * Only the first two separators are significant, so a code that itself contains a dot is
         * preserved as the remainder. The type and region segments are matched case-insensitively
         * against [InstrumentType] and [Region].
         *
         * @param value the canonical string to parse
         * @return the parsed identifier
         * @throws StoxioException with [MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID] when the value
         *         is blank, lacks the two separators, or names an unknown type or region
         */
        @JvmStatic
        fun parse(value: String): InstrumentId {
            val trimmed = value.trim()
            if (trimmed.isEmpty()) {
                throw StoxioException(MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID)
            }
            val firstDot = trimmed.indexOf(SEPARATOR)
            if (firstDot <= 0) {
                throw StoxioException(MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID)
            }
            val secondDot = trimmed.indexOf(SEPARATOR, firstDot + 1)
            // The code (after the second dot) must be non-empty, so the second dot cannot be the last
            // character; the region segment between the two dots must also be non-empty.
            if (secondDot <= firstDot + 1 || secondDot == trimmed.length - 1) {
                throw StoxioException(MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID)
            }
            val typeSegment = trimmed.substring(0, firstDot)
            val regionSegment = trimmed.substring(firstDot + 1, secondDot)
            val code = trimmed.substring(secondDot + 1)
            val type = runCatching {
                InstrumentType.valueOf(typeSegment.uppercase())
            }.getOrElse {
                throw StoxioException(MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID)
            }
            val region = runCatching {
                Region.valueOf(regionSegment.uppercase())
            }.getOrElse {
                throw StoxioException(MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID)
            }
            return InstrumentId(type, region, code)
        }

        /**
         * Builds an [InstrumentId] from a [type], [region] and [code], trimming the code so callers do
         * not have to. Prefer this over the constructor when the code comes from external input.
         *
         * @param type the asset class
         * @param region the market region
         * @param code the market code, trimmed before use
         * @return the identifier
         * @throws StoxioException with [MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID] when the code
         *         is blank
         */
        @JvmStatic
        fun of(type: InstrumentType, region: Region, code: String): InstrumentId {
            val trimmed = code.trim()
            if (trimmed.isEmpty()) {
                throw StoxioException(MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID)
            }
            return InstrumentId(type, region, trimmed)
        }
    }
}
