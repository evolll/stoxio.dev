package com.lamprism.stoxio.agent.history.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object ChatMessageResourceKind : SystemResourceKind {
    override fun getName(): String = "CHAT_MESSAGE"
    override fun getAliases(): List<String> = listOf()
}
