package com.lamprism.stoxio.agent.tools.macro

import com.lamprism.stoxio.agent.tools.ToolResultText

/**
 * Renders macroeconomic results as model-readable text.
 *
 * Example:
 * ```
 * Latest macro value: Consumer price index [CPI] (China [CN])
 * Value: 0.5 percent
 * Period: 2026-06
 * ```
 *
 * History uses the same labels followed by ordered observations:
 * ```
 * Macro history: Consumer price index [CPI] (China [CN]), 2 observations, oldest first
 * 1. 2026-05-01: 0.3 percent
 * ```
 *
 * @author RollW
 */
object MacroToolResultRenderer {

    fun renderLatest(region: String, value: MacroBrief): String = buildString {
        append("Latest macro value: ")
        append(indicatorText(value.indicator))
        append(" (")
        append(regionText(region))
        append(")")
        append("\nValue: ")
        append(value.value)
        if (value.unit.isNotBlank()) {
            append(" ")
            append(ToolResultText.inline(value.unit))
        }
        if (value.period.isNotBlank()) {
            append("\nPeriod: ")
            append(value.period)
        }
    }

    fun renderHistory(region: String, indicator: String, points: List<MacroHistoryPoint>): String {
        if (points.isEmpty()) {
            return "Macro history: no observations for $indicator ($region)."
        }
        return buildString {
            append("Macro history: ")
            append(indicatorText(indicator))
            append(" (")
            append(regionText(region))
            append("), ")
            append(points.size)
            append(" observations, oldest first")
            for ((index, point) in points.withIndex()) {
                append("\n")
                append(index + 1)
                append(". ")
                append(point.date)
                append(": ")
                append(point.value)
                if (point.unit.isNotBlank()) {
                    append(" ")
                    append(ToolResultText.inline(point.unit))
                }
            }
        }
    }

    private fun regionText(code: String): String = when (code) {
        "CN" -> ToolResultText.semanticCode("China", code)
        "US" -> ToolResultText.semanticCode("United States", code)
        else -> code
    }

    private fun indicatorText(code: String): String = when (code) {
        "GDP" -> ToolResultText.semanticCode("Gross domestic product", code)
        "CPI" -> ToolResultText.semanticCode("Consumer price index", code)
        "PPI" -> ToolResultText.semanticCode("Producer price index", code)
        "PMI" -> ToolResultText.semanticCode("Purchasing managers index", code)
        "RETAIL_SALES" -> ToolResultText.semanticCode("Retail sales", code)
        "INDUSTRIAL_PRODUCTION" -> ToolResultText.semanticCode("Industrial production", code)
        "TRADE_BALANCE" -> ToolResultText.semanticCode("Trade balance", code)
        "FX_RESERVES" -> ToolResultText.semanticCode("Foreign exchange reserves", code)
        "NEW_LOANS" -> ToolResultText.semanticCode("New loans", code)
        "RESERVE_REQUIREMENT_RATIO" -> ToolResultText.semanticCode("Reserve requirement ratio", code)
        "M2" -> ToolResultText.semanticCode("M2 money supply", code)
        "INTEREST_RATE" -> ToolResultText.semanticCode("Headline policy interest rate", code)
        "UNEMPLOYMENT" -> ToolResultText.semanticCode("Unemployment rate", code)
        "PAYROLL_EMPLOYMENT" -> ToolResultText.semanticCode("Payroll employment", code)
        "INITIAL_UNEMPLOYMENT_CLAIMS" -> ToolResultText.semanticCode("Initial unemployment claims", code)
        "CONSUMER_SENTIMENT" -> ToolResultText.semanticCode("Consumer sentiment", code)
        "TREASURY_3M" -> ToolResultText.semanticCode("3-month Treasury yield", code)
        "TREASURY_1Y" -> ToolResultText.semanticCode("1-year Treasury yield", code)
        "TREASURY_3Y" -> ToolResultText.semanticCode("3-year Treasury yield", code)
        "TREASURY_10Y" -> ToolResultText.semanticCode("10-year Treasury yield", code)
        else -> code
    }
}
