package com.lamprism.stoxio.market.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object BoardResourceKind : SystemResourceKind {
    override fun getName(): String = "BOARD"
    override fun getAliases(): List<String> = listOf()
}
