package com.lamprism.stoxio.agent.history.persistence

import tech.rollw.common.web.system.SystemResourceKind

object ChatMessageResourceKind : SystemResourceKind {
    override fun getName(): String = "CHAT_MESSAGE"
    override fun getAliases(): List<String> = listOf()
}
