package com.lamprism.stoxio.agent.credit

/**
 * Reads and updates the operator-controlled AI credit policy.
 *
 * @author RollW
 */
interface AiCreditPolicyManager {

    fun policy(): AiCreditPolicy

    fun update(policy: AiCreditPolicy): AiCreditPolicy
}
