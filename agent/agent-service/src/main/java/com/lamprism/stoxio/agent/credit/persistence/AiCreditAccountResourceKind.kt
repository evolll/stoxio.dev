package com.lamprism.stoxio.agent.credit.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object AiCreditAccountResourceKind : SystemResourceKind {
    override fun getName(): String = "AI_CREDIT_ACCOUNT"
    override fun getAliases(): List<String> = emptyList()
}
