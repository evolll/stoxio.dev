package com.lamprism.stoxio.portfolio.event

/**
 * Market-level event type that affects every holder of an instrument.
 *
 * @author RollW
 */
enum class InstrumentEventType {
    CASH_DIVIDEND,
    SPLIT,
    REVERSE_SPLIT,
    CORRECTION,
}
