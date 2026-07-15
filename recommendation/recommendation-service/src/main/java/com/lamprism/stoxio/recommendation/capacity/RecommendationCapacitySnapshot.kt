package com.lamprism.stoxio.recommendation.capacity

/**
 * Current database footprint, observable host disk headroom, and resulting protection level.
 *
 * @author RollW
 */
data class RecommendationCapacitySnapshot(
    val databaseBytes: Long,
    val availableDiskBytes: Long? = null,
    val diskProbePath: String? = null,
    val diskProbeStatus: RecommendationDiskProbeStatus = RecommendationDiskProbeStatus.AUTO_UNAVAILABLE,
    val status: RecommendationCapacityStatus,
)
