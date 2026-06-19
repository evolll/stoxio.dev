package com.lamprism.stoxio.agent.history.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object ConversationSummaryResourceKind : SystemResourceKind {
    override fun getName(): String = "CONVERSATION_SUMMARY"
    override fun getAliases(): List<String> = listOf()
}
