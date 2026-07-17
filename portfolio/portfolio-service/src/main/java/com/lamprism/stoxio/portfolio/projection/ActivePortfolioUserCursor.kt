package com.lamprism.stoxio.portfolio.projection

/**
 * Streams users with active portfolio positions in stable id order.
 *
 * @author RollW
 */
interface ActivePortfolioUserCursor {
    fun after(afterUserId: Long?, limit: Int): List<Long>
}
