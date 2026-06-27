package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.portfolio.transaction.TransactionRecord
import com.lamprism.stoxio.portfolio.transaction.TransactionType
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Admin projection of one transaction record.
 *
 * @author RollW
 */
data class TransactionView(
    val instrumentId: String,
    val txType: TransactionType,
    val quantity: BigDecimal,
    val price: BigDecimal,
    val currency: String,
    val txDate: LocalDate,
) {
    companion object {
        @JvmStatic
        fun from(record: TransactionRecord): TransactionView = TransactionView(
            instrumentId = record.instrumentId.toString(),
            txType = record.type,
            quantity = record.quantity,
            price = record.price,
            currency = record.currency,
            txDate = record.txDate,
        )
    }
}
