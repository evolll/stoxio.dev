package com.lamprism.stoxio.market.upstream.eastmoney

/**
 * EastMoney transport failure annotated with the outbound channel selected for the request.
 *
 * @author RollW
 */
class EastMoneyHttpException(
    val channelId: String,
    cause: Throwable,
) : RuntimeException(cause)
