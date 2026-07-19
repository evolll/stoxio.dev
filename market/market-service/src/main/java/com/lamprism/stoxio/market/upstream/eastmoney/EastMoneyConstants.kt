package com.lamprism.stoxio.market.upstream.eastmoney

import java.time.format.DateTimeFormatter

/**
 * Shared EastMoney push2 request constants.
 *
 * These values were duplicated across the per-type collectors before they were merged into a single
 * provider collector. Centralizing them keeps the field codes and secid prefixes in one place so a
 * future upstream tweak stays local.
 *
 * @author RollW
 */
object EastMoneyConstants {

    /**
     * Date format for the push2his candle range parameters (yyyyMMdd).
     */
    val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")

    /**
     * Quote field codes: latest price, code, name, day change percent.
     */
    const val QUOTE_FIELDS = "f43,f44,f45,f46,f47,f57,f58,f170"

    /**
     * Batch quote field codes for the `ulist.np` endpoint. Adds `f12` (code) and `f13` (market) on top
     * of the single-quote fields so each `data.diff[]` row can be mapped back to its request secid.
     */
    const val BATCH_QUOTE_FIELDS = "f43,f44,f45,f46,f47,f57,f58,f170,f12,f13"

    /**
     * Candle meta field codes (push2his fields1).
     */
    const val CANDLE_FIELDS_META = "f1,f2,f3,f4,f5,f6"

    /**
     * Candle per-bar field codes (push2his fields2).
     */
    const val CANDLE_FIELDS_BARS = "f51,f52,f53,f54,f55,f56,f57"

    /**
     * Intraday trend field codes used by the EastMoney `trends2` endpoint. The endpoint returns
     * one-minute bars for the recent trading window and does not support adjustment modes.
     */
    const val INTRADAY_FIELDS_META = "f1,f2,f3,f4,f5,f6,f7,f8,f9,f10,f11,f12,f13"

    const val INTRADAY_FIELDS_BARS = "f51,f52,f53,f54,f55,f56,f57,f58"

    /**
     * Forward adjustment mode for candles.
     */
    const val FQT_FORWARD = "1"

    /**
     * Raw, non-adjusted candle mode.
     */
    const val FQT_NONE = "0"

    /**
     * Earliest start sentinel for the candle range.
     */
    const val BEG_EARLIEST = "0"

    /**
     * Latest end sentinel for the candle range.
     */
    const val END_LATEST = "20500101"

    /**
     * Shanghai exchange secid prefix.
     */
    const val SHANGHAI_PREFIX = "1"

    /**
     * Shenzhen exchange secid prefix.
     */
    const val SHENZHEN_PREFIX = "0"

    /**
     * Hong Kong exchange secid prefix.
     */
    const val HONG_KONG_PREFIX = "116"
}
