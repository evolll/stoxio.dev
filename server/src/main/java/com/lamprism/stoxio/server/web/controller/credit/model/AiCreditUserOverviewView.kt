package com.lamprism.stoxio.server.web.controller.credit.model

/**
 * User-facing credit account overview without operator-only policy details.
 *
 * @author RollW
 */
data class AiCreditUserOverviewView(
    val balance: AiCreditBalanceView,
    val purchaseEnabled: Boolean,
    val refundEnabled: Boolean,
)
