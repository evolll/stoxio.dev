package com.lamprism.stoxio.portfolio.transaction.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object TransactionRecordResourceKind : SystemResourceKind {
    override fun getName(): String = "TRANSACTION_RECORD"
    override fun getAliases(): List<String> = listOf()
}
