package com.lamprism.stoxio.market.persistence

import tech.rollw.common.web.system.SystemResourceKind

object QuoteResourceKind : SystemResourceKind {
    override fun getName(): String = "QUOTE"
    override fun getAliases(): List<String> = listOf()
}
