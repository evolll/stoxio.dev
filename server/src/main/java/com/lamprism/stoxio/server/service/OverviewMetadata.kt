package com.lamprism.stoxio.server.service

/**
 * Aggregate counts across the system.
 *
 * @author RollW
 */
data class OverviewMetadata(
    val userCount: Long,
    val holdingCount: Long,
    val conversationCount: Long,
    val quoteCount: Long,
    val newsCount: Long,
)
