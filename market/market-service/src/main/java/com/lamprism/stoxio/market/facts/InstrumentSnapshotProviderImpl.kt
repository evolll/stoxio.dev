package com.lamprism.stoxio.market.facts

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.facts.persistence.InstrumentSnapshotEntity
import com.lamprism.stoxio.market.facts.persistence.InstrumentSnapshotRepository
import java.time.Instant
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Repository-backed instrument snapshot provider.
 *
 * @author RollW
 */
@Service
class InstrumentSnapshotProviderImpl(
    private val instrumentSnapshotRepository: InstrumentSnapshotRepository,
) : InstrumentSnapshotProvider {

    override fun findLatest(instrumentId: InstrumentId, type: InstrumentSnapshotType): InstrumentSnapshot? {
        return instrumentSnapshotRepository.findLatest(instrumentId, type)?.toSnapshot()
    }

    override fun findRecent(
        instrumentId: InstrumentId,
        type: InstrumentSnapshotType,
        limit: Int,
    ): List<InstrumentSnapshot> {
        return instrumentSnapshotRepository.findRecent(instrumentId, type, limit).map { entity -> entity.toSnapshot() }
    }

    @Transactional
    override fun save(snapshot: InstrumentSnapshot): InstrumentSnapshot {
        require(snapshot.type == snapshot.payload.snapshotType) {
            "Instrument snapshot type must match payload type."
        }
        val existing = instrumentSnapshotRepository.findExact(
            snapshot.instrumentId,
            snapshot.type,
            snapshot.observedAt,
        )
        if (existing == null) {
            return instrumentSnapshotRepository.save(InstrumentSnapshotEntity.from(snapshot)).toSnapshot()
        }
        existing.payload = snapshot.payload
        existing.updatedAt = Instant.now()
        return instrumentSnapshotRepository.save(existing).toSnapshot()
    }

    @Transactional
    override fun saveIfChanged(snapshot: InstrumentSnapshot): InstrumentSnapshot? {
        val latest = instrumentSnapshotRepository.findLatest(snapshot.instrumentId, snapshot.type)
        if (latest?.payload == snapshot.payload) {
            return null
        }
        return save(snapshot)
    }
}
