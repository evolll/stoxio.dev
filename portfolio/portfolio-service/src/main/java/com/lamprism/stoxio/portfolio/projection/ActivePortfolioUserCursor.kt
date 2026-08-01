package com.lamprism.stoxio.portfolio.projection

/**
 * Streams users referenced by durable portfolio facts in stable id order.
 *
 * @author RollW
 */
interface ActivePortfolioUserCursor {
    fun after(afterUserId: Long?, limit: Int): List<Long>
}
