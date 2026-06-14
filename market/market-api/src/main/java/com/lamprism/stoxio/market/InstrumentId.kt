package com.lamprism.stoxio.market

import com.lamprism.stoxio.common.StoxioException

/**
 * The unified, deterministic identifier for any financial instrument.
 *
 * An instrument is identified by its [type] plus its market [code] (the upstream ticker, for
 * example "00700", "600519", "AAPL" or "USDCNH"). The pair is rendered to a single external core id
 * through [canonical], for example "STOCK_HK.00700".
 *
 * The identifier is deterministic: it can be derived from and parsed back to type and code without
 * any database lookup. This matters because instruments cannot all be pre-stored, so an on-demand
 * query must be able to resolve the type and code and route to the right collector on the fly.
 *
 * @param type the instrument type, which selects the collector and the upstream routing
 * @param code the market code (upstream ticker), kept verbatim so the canonical form is reversible
 *
 * @author RollW
 */
data class InstrumentId(
    val type: InstrumentType,
    val code: String,
) {

    /**
     * The single external core id, rendered as "TYPE.code", for example "STOCK_HK.00700".
     *
     * This is stable, parseable and used as the resource id exposed to callers and persisted as the
     * entity resource id.
     */
    val canonical: String
        get() = "${type.name}$SEPARATOR$code"

    override fun toString(): String {
        return canonical
    }

    companion object {

        private const val SEPARATOR = "."

        /**
         * Parses a canonical instrument id such as "STOCK_HK.00700" back into an [InstrumentId].
         *
         * Only the first separator is significant so codes that themselves contain a dot are
         * preserved. The type segment is matched case-insensitively against [InstrumentType].
         *
         * @param value the canonical string to parse
         * @return the parsed identifier
         * @throws StoxioException with [MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID] when the value
         *         is blank, has no separator, or names an unknown type
         */
        @JvmStatic
        fun parse(value: String): InstrumentId {
            val trimmed = value.trim()
            if (trimmed.isEmpty()) {
                throw StoxioException(MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID)
            }
            val separatorIndex = trimmed.indexOf(SEPARATOR)
            if (separatorIndex <= 0 || separatorIndex == trimmed.length - 1) {
                throw StoxioException(MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID)
            }
            val typeSegment = trimmed.substring(0, separatorIndex)
            val code = trimmed.substring(separatorIndex + 1)
            val type = runCatching {
                InstrumentType.valueOf(typeSegment.uppercase())
            }.getOrElse {
                throw StoxioException(MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID)
            }
            return InstrumentId(type, code)
        }

        /**
         * Builds an [InstrumentId] from a [type] and [code], trimming the code so callers do not
         * have to. Prefer this over the constructor when the code comes from external input.
         *
         * @param type the instrument type
         * @param code the market code, trimmed before use
         * @return the identifier
         * @throws StoxioException with [MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID] when the code
         *         is blank
         */
        @JvmStatic
        fun of(type: InstrumentType, code: String): InstrumentId {
            val trimmed = code.trim()
            if (trimmed.isEmpty()) {
                throw StoxioException(MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID)
            }
            return InstrumentId(type, trimmed)
        }
    }
}
