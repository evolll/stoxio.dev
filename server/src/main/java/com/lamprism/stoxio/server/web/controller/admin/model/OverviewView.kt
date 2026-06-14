package com.lamprism.stoxio.server.web.controller.admin.model

/**
 * Aggregate counts shown on the admin dashboard: how many users, holdings, conversations, stored
 * quote snapshots and stored news items exist.
 *
 * @author RollW
 */
data class OverviewView(
    val userCount: Long,
    val holdingCount: Long,
    val conversationCount: Long,
    val quoteCount: Long,
    val newsCount: Long,
)
