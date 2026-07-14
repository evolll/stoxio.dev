package com.lamprism.stoxio.user.service

import com.lamprism.stoxio.user.InvestmentPreference
import com.lamprism.stoxio.user.InvestmentPreferenceProvider
import com.lamprism.stoxio.user.PreferenceKeys
import com.lamprism.stoxio.user.UserPreferenceProvider
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Stores the cohesive investment preference in the existing user preference key-value record.
 *
 * @author RollW
 */
@Service
class InvestmentPreferenceProviderImpl(
    private val userPreferenceProvider: UserPreferenceProvider,
    private val objectMapper: ObjectMapper,
) : InvestmentPreferenceProvider {

    override fun get(userId: Long): InvestmentPreference {
        val stored = userPreferenceProvider.get(userId, PreferenceKeys.INVESTMENT_PREFERENCE)
            ?: return InvestmentPreference()
        require(stored.isNotBlank()) {
            "Stored investment preference must not be blank."
        }
        return objectMapper.readValue(stored, InvestmentPreference::class.java).canonicalized()
    }

    override fun set(userId: Long, preference: InvestmentPreference): InvestmentPreference {
        val canonical = preference.canonicalized()
        val serialized = objectMapper.writeValueAsString(canonical)
        require(serialized.length <= InvestmentPreference.MAXIMUM_STORED_LENGTH) {
            "Serialized investment preference exceeds the current storage limit."
        }
        userPreferenceProvider.set(userId, PreferenceKeys.INVESTMENT_PREFERENCE, serialized)
        return canonical
    }
}
