package com.lamprism.stoxio.job

/**
 * Small rule configuration bag for code-owned rules.
 *
 * @author RollW
 */
data class JobRuleConfig(
    val values: Map<String, Any?> = emptyMap(),
)
