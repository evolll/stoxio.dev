package com.lamprism.stoxio.market.technical

/**
 * Availability state of a technical analysis snapshot.
 *
 * @author RollW
 */
enum class TechnicalAnalysisStatus {
    AVAILABLE,
    INSUFFICIENT_HISTORY,
    UNAVAILABLE,
    UNSUPPORTED,
}
