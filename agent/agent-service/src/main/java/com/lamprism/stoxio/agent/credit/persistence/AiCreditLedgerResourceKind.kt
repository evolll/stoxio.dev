package com.lamprism.stoxio.agent.credit.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object AiCreditLedgerResourceKind : SystemResourceKind {
    override fun getName(): String = "AI_CREDIT_LEDGER"
    override fun getAliases(): List<String> = emptyList()
}
