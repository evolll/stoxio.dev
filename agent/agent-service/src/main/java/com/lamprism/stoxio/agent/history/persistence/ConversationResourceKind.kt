package com.lamprism.stoxio.agent.history.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object ConversationResourceKind : SystemResourceKind {
    override fun getName(): String = "CONVERSATION"
    override fun getAliases(): List<String> = listOf()
}
