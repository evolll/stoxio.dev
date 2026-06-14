package com.lamprism.stoxio.agent.tools

data class QuoteBrief(
    val instrumentId: String,
    val name: String,
    val last: String,
    val changePercent: Double,
)
