package com.lamprism.stoxio.market.profile.collector.fund.cninfo

/**
 * Extracts plain disclosure text from downloaded CNINFO files.
 *
 * @author RollW
 */
interface CninfoDisclosureTextExtractor {
    fun extract(bytes: ByteArray): String?
}
