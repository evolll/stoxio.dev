package com.lamprism.stoxio.portfolio.transaction

import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Write-side transaction journal used by portfolio use cases.
 *
 * @author RollW
 */
interface TransactionRecorder {
    fun record(
        userId: Long,
        instrumentId: InstrumentId,
        type: TransactionType,
        quantity: BigDecimal,
        price: BigDecimal,
        currency: String,
        fxRate: BigDecimal,
        txDate: LocalDate,
    )
}
