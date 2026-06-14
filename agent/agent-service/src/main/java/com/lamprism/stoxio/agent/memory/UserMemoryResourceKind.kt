package com.lamprism.stoxio.agent.memory

import tech.rollw.common.web.system.SystemResourceKind

object UserMemoryResourceKind : SystemResourceKind {
    override fun getName(): String = "USER_MEMORY"
    override fun getAliases(): List<String> = listOf()
}
