package com.lamprism.stoxio.user

/**
 * Well-known preference keys.
 *
 * @author RollW
 */
object PreferenceKeys {
    const val LANGUAGE = "language"
    const val CURRENCY = "currency"
    const val INVESTMENT_PREFERENCE = "investment_preference"
    // risk_tolerance moved to UserMemory (MemoryEntryType.PREFERENCE); the agent fetches it via
    // recallMemory("risk-tolerance") and the richer content field captures nuances the old KV could not.
}
