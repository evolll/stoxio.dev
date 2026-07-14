package com.lamprism.stoxio.recommendation

/**
 * Supported reasons for recalling an instrument into the work pool.
 *
 * @author RollW
 */
enum class RecommendationRecallType {
    INDEX_CONSTITUENT,
    ETF_CATALOG,
    ETF_RANKING,
    FUND_RANKING,
    USER_HOLDING,
    USER_WATCHLIST,
}
