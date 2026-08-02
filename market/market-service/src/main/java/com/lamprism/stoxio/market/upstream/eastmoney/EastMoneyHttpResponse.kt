package com.lamprism.stoxio.market.upstream.eastmoney

/**
 * Raw EastMoney response body with the outbound channel that carried the request.
 *
 * Keeping the payload as bytes avoids creating a second large character buffer before Jackson
 * parses it. Parsers that need text can still decode only the small fields that require it.
 *
 * @author RollW
 */
data class EastMoneyHttpResponse(
    val body: ByteArray,
    val channelId: String,
)
