package com.lamprism.stoxio.recommendation.capacity

/**
 * Observability state of database-host disk headroom.
 *
 * @author RollW
 */
enum class RecommendationDiskProbeStatus {
    AVAILABLE,
    AUTO_UNAVAILABLE,
    CONFIGURED_PATH_INVALID,
}
