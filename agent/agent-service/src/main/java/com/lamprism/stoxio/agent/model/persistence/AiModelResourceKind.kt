package com.lamprism.stoxio.agent.model.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object AiModelResourceKind : SystemResourceKind {
    override fun getName(): String = "AI_MODEL"
    override fun getAliases(): List<String> = emptyList()
}
