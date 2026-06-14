package com.lamprism.stoxio.server.service

/**
 * Composed admin dashboard data: aggregate counts across the system.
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
