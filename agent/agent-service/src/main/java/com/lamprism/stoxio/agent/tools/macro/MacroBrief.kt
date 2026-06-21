package com.lamprism.stoxio.agent.tools.macro

/**
 * Slim data class for the latest macro value, designed to minimize LLM token usage.
 *
 * @author RollW
 */
data class MacroBrief(
    val indicator: String,
    val value: String,
    val period: String,
    val unit: String,
)
