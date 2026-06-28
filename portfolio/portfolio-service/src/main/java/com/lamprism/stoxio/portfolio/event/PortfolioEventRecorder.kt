package com.lamprism.stoxio.portfolio.event

/**
 * Internal writer for user-specific portfolio events produced from instrument events.
 *
 * @author RollW
 */
interface PortfolioEventRecorder {
    fun recordFromInstrumentEvent(
        userId: Long,
        source: InstrumentEvent,
        payload: PortfolioEventPayload,
    ): PortfolioEvent
}
