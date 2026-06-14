package com.lamprism.stoxio.market.news

/**
 * The kinds of market news this module collects and serves.
 *
 * GENERAL is the broad default feed shown when no specific category is requested, STOCK is news tied
 * to one instrument, MARKET is broad market commentary, ANNOUNCEMENT covers issuer disclosures,
 * RESEARCH is analyst coverage, INTERNATIONAL and DOMESTIC split coverage by region, and POLICY is
 * regulatory or macro policy news.
 *
 * @author RollW
 */
enum class NewsCategory {
    GENERAL,
    STOCK,
    MARKET,
    ANNOUNCEMENT,
    RESEARCH,
    INTERNATIONAL,
    DOMESTIC,
    POLICY,
}
