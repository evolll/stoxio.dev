package com.lamprism.stoxio.agent.credit

/**
 * Creates a pending AI credit order from a previously evaluated commercial quote.
 *
 * Creating an order does not grant any credit. A trusted payment adapter must settle verified
 * payment before the order can affect the account balance.
 *
 * @author RollW
 */
interface AiCreditOrderCreator {

    fun create(userId: Long, quote: AiCreditOfferQuote): AiCreditOrder
}
