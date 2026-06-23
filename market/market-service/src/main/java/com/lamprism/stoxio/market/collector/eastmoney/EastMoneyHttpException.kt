package com.lamprism.stoxio.market.collector.eastmoney

/**
 * EastMoney transport failure annotated with the outbound channel selected for the request.
 *
 * @author RollW
 */
class EastMoneyHttpException(
    val channelId: String,
    cause: Throwable,
) : RuntimeException(cause)
