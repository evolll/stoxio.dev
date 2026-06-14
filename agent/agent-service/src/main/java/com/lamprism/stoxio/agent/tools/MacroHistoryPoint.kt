package com.lamprism.stoxio.agent.tools

/**
 * Slim data class for a historical macro data point.
 */
data class MacroHistoryPoint(
    val date: String,
    val value: String,
    val unit: String,
)
