package com.lamprism.stoxio.recommendation

/**
 * Contract for persisted recommendation payloads with explicit schema evolution.
 *
 * @author RollW
 */
interface VersionedRecommendationPayload {
    val schemaVersion: Int
}
