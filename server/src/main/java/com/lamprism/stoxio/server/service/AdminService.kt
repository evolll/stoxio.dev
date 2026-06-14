package com.lamprism.stoxio.server.service

/**
 * Composed admin operations that aggregate data from multiple domain modules. The controller
 * depends on this single service rather than reaching into individual repositories.
 *
 * @author RollW
 */
interface AdminService {

    /**
     * Returns aggregate counts across the system for the admin dashboard.
     */
    fun overview(): OverviewMetadata

    /**
     * Returns the freshness snapshot of stored market data.
     */
    fun collectionStatus(): CollectionStatus

    /**
     * Runs all data collectors once (quotes, news, macro).
     */
    fun triggerCollection()
}
