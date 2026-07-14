package com.lamprism.stoxio.user

/**
 * Reads and replaces the current user's structured investment preference.
 *
 * @author RollW
 */
interface InvestmentPreferenceProvider {
    fun get(userId: Long): InvestmentPreference

    fun set(userId: Long, preference: InvestmentPreference): InvestmentPreference
}
