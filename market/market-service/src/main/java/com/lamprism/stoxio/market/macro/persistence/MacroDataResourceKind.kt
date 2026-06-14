package com.lamprism.stoxio.market.macro.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object MacroDataResourceKind : SystemResourceKind {
    override fun getName(): String = "MACRO_DATA"
    override fun getAliases(): List<String> = listOf()
}
