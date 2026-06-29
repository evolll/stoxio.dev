package com.lamprism.stoxio.server.web.controller.portfolio.model

import java.math.BigDecimal
import java.time.LocalDate

/**
 * Request body for recording a quantity adjustment on a portfolio instrument.
 *
 * @author RollW
 */
data class QuantityAdjustmentRequest(
    val eventDate: LocalDate,
    val quantityDelta: BigDecimal,
)
