package com.lamprism.stoxio.server.service

/**
 * Composes system dashboard data and collection maintenance actions from domain modules. Web
 * controllers depend on this role rather than reaching into individual repositories.
 *
 * @author RollW
 */
interface SystemOperationsFacade {

    /**
     * Returns aggregate counts across the system dashboard.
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
