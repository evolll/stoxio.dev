package com.lamprism.stoxio.agent.credit.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object AiCreditOrderResourceKind : SystemResourceKind {
    override fun getName(): String = "AI_CREDIT_ORDER"
    override fun getAliases(): List<String> = emptyList()
}
