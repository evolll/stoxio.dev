package com.lamprism.stoxio.market.collector.eastmoney

/**
 * Raw EastMoney response body with the outbound channel that carried the request.
 *
 * @author RollW
 */
data class EastMoneyHttpResponse(
    val body: String,
    val channelId: String,
)
