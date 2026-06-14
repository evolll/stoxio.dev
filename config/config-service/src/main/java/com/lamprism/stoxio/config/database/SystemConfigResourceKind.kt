package com.lamprism.stoxio.config.database

import tech.rollw.common.web.system.SystemResourceKind

object SystemConfigResourceKind : SystemResourceKind {
    override fun getName(): String = "SYSTEM_CONFIG"
    override fun getAliases(): List<String> = listOf()
}
