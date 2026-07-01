package com.lamprism.stoxio.market.profile

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.profile.persistence.InstrumentProfileEntity
import com.lamprism.stoxio.market.profile.persistence.InstrumentProfileRepository
import java.time.LocalDate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Repository-backed instrument profile provider.
 *
 * @author RollW
 */
@Service
class InstrumentProfileProviderImpl(
    private val instrumentProfileRepository: InstrumentProfileRepository,
) : InstrumentProfileProvider {

    override fun findEffective(
        instrumentId: InstrumentId,
        type: InstrumentProfileType,
        date: LocalDate,
    ): InstrumentProfile? {
        return instrumentProfileRepository.findEffective(instrumentId, type, date)?.toProfile()
    }

    override fun findEffective(
        instrumentId: InstrumentId,
        date: LocalDate,
    ): List<InstrumentProfile> {
        return instrumentProfileRepository.findEffective(instrumentId, date).map { it.toProfile() }
    }

    override fun findLatest(
        instrumentId: InstrumentId,
        type: InstrumentProfileType,
    ): InstrumentProfile? {
        return instrumentProfileRepository.findLatest(instrumentId, type)?.toProfile()
    }

    override fun findLatest(instrumentId: InstrumentId): List<InstrumentProfile> {
        return instrumentProfileRepository.findLatest(instrumentId).map { it.toProfile() }
    }

    @Transactional
    override fun save(profile: InstrumentProfile): InstrumentProfile {
        require(isPayloadForType(profile.payload, profile.type)) {
            "Profile payload type must match profile type"
        }
        requireValidPayload(profile.payload)
        val existing = instrumentProfileRepository.findExact(profile.instrumentId, profile.type, profile.effectiveDate)
        if (existing == null) {
            return instrumentProfileRepository.save(InstrumentProfileEntity.from(profile)).toProfile()
        }
        existing.payload = profile.payload
        existing.collectedAt = profile.collectedAt
        return instrumentProfileRepository.save(existing).toProfile()
    }

    private fun isPayloadForType(payload: InstrumentProfilePayload, type: InstrumentProfileType): Boolean {
        return when (type) {
            InstrumentProfileType.TRADE_CONSTRAINTS -> payload is InstrumentTradeConstraintsProfile
            InstrumentProfileType.FEE_SCHEDULE -> payload is InstrumentFeeScheduleProfile
            InstrumentProfileType.CONTRACT_SPEC -> payload is InstrumentContractSpecProfile
        }
    }

    private fun requireValidPayload(payload: InstrumentProfilePayload) {
        if (payload is InstrumentFeeScheduleProfile) {
            require(payload.schedule.currency == Money.zero(payload.schedule.currency).currency) {
                "Fee schedule currency must be normalized"
            }
        }
    }
}
