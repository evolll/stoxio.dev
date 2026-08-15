package com.lamprism.stoxio.agent.credit.strategy

import java.time.Instant

/**
 * Reads and replaces the operator-controlled commercial strategy.
 *
 * @author RollW
 */
interface AiCreditStrategyCatalog {

    fun current(): AiCreditStrategy

    fun enabledOffers(at: Instant): List<AiCreditOffer>

    fun replace(strategy: AiCreditStrategy): AiCreditStrategy
}
