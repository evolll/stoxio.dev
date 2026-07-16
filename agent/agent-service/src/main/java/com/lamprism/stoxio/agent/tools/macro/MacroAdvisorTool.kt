package com.lamprism.stoxio.agent.tools.macro

import com.lamprism.stoxio.agent.tools.HeadlessAdvisorTool
import com.lamprism.stoxio.agent.tools.ToolArguments
import com.lamprism.stoxio.agent.tools.ToolResultText
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroQuery
import com.lamprism.stoxio.market.macro.MacroRegion
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import org.springframework.stereotype.Component

/**
 * @author RollW
 */
@Component
class MacroAdvisorTool(
    private val macroQuery: MacroQuery,
) : HeadlessAdvisorTool {

    @Tool(
        name = "macro_get_latest",
        value = [
            "Get the latest value for one macroeconomic indicator in one region. Region is required: CN for China, US for the United States.",
        ],
    )
    fun getLatest(
        @P(name = "region", description = "Region: CN (China) or US (United States)") region: String,
        @P(
            name = "indicator",
            description = "Indicator name, e.g. GDP, CPI, PPI, PMI, M2, INTEREST_RATE, UNEMPLOYMENT, TREASURY_10Y",
        ) indicator: String,
    ): String {
        val parsedRegion = parseRegion(region)
            ?: return ToolResultText.failure(unknownRegionMessage(region))
        val parsed = parseIndicator(indicator)
            ?: return ToolResultText.failure(unknownIndicatorMessage(indicator))
        val point = macroQuery.latestValue(parsedRegion, parsed)
            ?: return MacroToolResultRenderer.renderLatest(
                parsedRegion.name,
                MacroBrief(parsed.name, "N/A", "", ""),
            )
        return MacroToolResultRenderer.renderLatest(
            parsedRegion.name,
            MacroBrief(
                parsed.name,
                point.value.toPlainString(),
                point.period ?: point.date.toString(),
                point.unit ?: "",
            ),
        )
    }

    @Tool(
        name = "macro_get_history",
        value = [
            "Get recent historical values for one macroeconomic indicator in one region, oldest first. Region is required: CN or US. n is capped at 20.",
        ],
    )
    fun getHistory(
        @P(name = "region", description = "Region: CN (China) or US (United States)") region: String,
        @P(
            name = "indicator",
            description = "Indicator name, e.g. GDP, CPI, PPI, PMI, M2, INTEREST_RATE, UNEMPLOYMENT, TREASURY_10Y",
        ) indicator: String,
        @P(name = "n", description = "Number of recent data points to return, max 20") n: Int,
    ): String {
        val parsedRegion = parseRegion(region)
            ?: return ToolResultText.failure(unknownRegionMessage(region))
        val parsed = parseIndicator(indicator)
            ?: return ToolResultText.failure(unknownIndicatorMessage(indicator))
        val limit = ToolArguments.coerceLimit(n, 20)
        val points = macroQuery.history(parsedRegion, parsed, limit).map {
            MacroHistoryPoint(it.date.toString(), it.value.toPlainString(), it.unit ?: "")
        }
        return MacroToolResultRenderer.renderHistory(parsedRegion.name, parsed.name, points)
    }

    private fun parseRegion(region: String): MacroRegion? =
        runCatching {
            MacroRegion.valueOf(region.trim().uppercase())
        }.getOrNull()

    private fun parseIndicator(indicator: String): MacroIndicator? =
        runCatching {
            MacroIndicator.valueOf(indicator.trim().uppercase())
        }.getOrNull()

    private fun unknownRegionMessage(region: String): String =
        "Unknown region '$region'. Valid values: ${MacroRegion.entries.joinToString(", ") { it.name }}."

    private fun unknownIndicatorMessage(indicator: String): String =
        "Unknown indicator '$indicator'. Valid values: ${MacroIndicator.entries.joinToString(", ") { it.name }}."
}
