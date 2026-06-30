package com.lamprism.stoxio.market.profile.collection

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.profile.InstrumentProfile
import com.lamprism.stoxio.market.profile.InstrumentProfilePayload
import com.lamprism.stoxio.market.profile.InstrumentProfileProvider
import java.time.Instant
import java.time.LocalDate
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Stores profile candidates only when they introduce a new effective fact.
 *
 * @author RollW
 */
@Service
class InstrumentProfileChangeDetectorImpl(
    private val instrumentProfileProvider: InstrumentProfileProvider,
    private val objectMapper: ObjectMapper,
) : InstrumentProfileChangeDetector {
    override fun saveIfChanged(instrumentId: InstrumentId, candidate: CollectedInstrumentProfile): InstrumentProfile? {
        val current = instrumentProfileProvider.findEffective(
            instrumentId = instrumentId,
            type = candidate.type,
            date = candidate.effectiveDate,
        )
        if (current != null && samePayload(current.payload, candidate.payload)) {
            return null
        }
        return instrumentProfileProvider.save(
            InstrumentProfile(
                instrumentId = instrumentId,
                type = candidate.type,
                effectiveDate = candidate.effectiveDate,
                payload = candidate.payload,
                collectedAt = candidate.collectedAt,
                createdAt = Instant.EPOCH,
                updatedAt = Instant.EPOCH,
            ),
        )
    }

    override fun saveAllChanged(
        instrumentId: InstrumentId,
        candidates: List<CollectedInstrumentProfile>,
    ): List<InstrumentProfile> {
        val saved = ArrayList<InstrumentProfile>()
        for (candidate in candidates.sortedWith(compareBy({ it.type }, { it.effectiveDate }))) {
            saveIfChanged(instrumentId, candidate)?.let { profile -> saved.add(profile) }
        }
        return saved
    }

    private fun samePayload(left: InstrumentProfilePayload, right: InstrumentProfilePayload): Boolean {
        return objectMapper.writeValueAsString(left) == objectMapper.writeValueAsString(right)
    }
}
