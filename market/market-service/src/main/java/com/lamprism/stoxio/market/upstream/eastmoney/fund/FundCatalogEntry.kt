package com.lamprism.stoxio.market.upstream.eastmoney.fund

/**
 * One open-ended fund from the EastMoney full fund list (fundcode_search.js). Carries just the
 * fields needed to authoritatively identify a fund and offer it in search: the six-digit code, the
 * display name, and the fund category label (for example "混合型-灵活").
 *
 * @author RollW
 */
data class FundCatalogEntry(
    val code: String,
    val name: String,
    val category: String,
)
