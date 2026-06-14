package com.lamprism.stoxio.portfolio.persistence

import tech.rollw.common.web.system.SystemResourceKind

object TransactionRecordResourceKind : SystemResourceKind {
    override fun getName(): String = "TRANSACTION_RECORD"
    override fun getAliases(): List<String> = listOf()
}
