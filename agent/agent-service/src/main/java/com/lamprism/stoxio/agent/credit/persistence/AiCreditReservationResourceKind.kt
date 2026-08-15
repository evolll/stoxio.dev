package com.lamprism.stoxio.agent.credit.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object AiCreditReservationResourceKind : SystemResourceKind {
    override fun getName(): String = "AI_CREDIT_RESERVATION"
    override fun getAliases(): List<String> = emptyList()
}
