package com.lamprism.stoxio.agent.tools.macro

/**
 * Slim data class for a historical macro data point.
 *
 * @author RollW
 */
data class MacroHistoryPoint(
    val date: String,
    val value: String,
    val unit: String,
)
