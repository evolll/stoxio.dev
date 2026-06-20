package com.lamprism.stoxio.server.web.controller.admin.model

/**
 * Per-category counts of a user's related data, shown as drill-in entries on the admin user-detail
 * page.
 *
 * @author RollW
 */
data class UserDataCountsView(
    val conversations: Long,
    val messages: Long,
    val holdings: Long,
    val transactions: Long,
    val watchlist: Long,
    val memory: Long,
    val invitationUsages: Long,
)
