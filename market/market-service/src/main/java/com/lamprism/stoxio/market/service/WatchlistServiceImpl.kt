package com.lamprism.stoxio.market.service

import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.WatchlistService
import com.lamprism.stoxio.market.persistence.InstrumentEntity.Companion.toEntity
import com.lamprism.stoxio.market.persistence.InstrumentRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Default watchlist backed by the instrument table. Each add is idempotent: re-adding an instrument
 * with the same canonical id returns the stored entry without modification.
 *
 * Instruments are keyed by their canonical id ("TYPE.REGION.code"), so the same code can coexist
 * across types/regions without collision.
 *
 * @author RollW
 */
@Service
class WatchlistServiceImpl(
    private val instrumentRepository: InstrumentRepository,
) : WatchlistService {

    override fun listAll(): List<Instrument> =
        instrumentRepository.findWatched().map { it.toInstrument() }

    @Transactional
    override fun add(instrument: Instrument): Instrument {
        val id = InstrumentId.of(instrument.type, instrument.region, instrument.code)
        val existing = instrumentRepository.findByCode(id)
        if (existing != null) {
            if (!existing.watched) {
                existing.watched = true
                return instrumentRepository.save(existing).toInstrument()
            }
            return existing.toInstrument()
        }
        val entity = instrument.toEntity().also { it.watched = true }
        return instrumentRepository.save(entity).toInstrument()
    }

    @Transactional
    override fun markWatched(instrumentId: InstrumentId, name: String) {
        val existing = instrumentRepository.findByCode(instrumentId)
        if (existing != null) {
            if (!existing.watched) {
                existing.watched = true
                instrumentRepository.save(existing)
            }
            return
        }
        val instrument =
            Instrument(code = instrumentId.code, name = name, type = instrumentId.type, region = instrumentId.region)
        instrumentRepository.save(instrument.toEntity().also { it.watched = true })
    }

    @Transactional
    override fun landDiscovered(instruments: List<Instrument>) {
        for (instrument in instruments) {
            val id = InstrumentId.of(instrument.type, instrument.region, instrument.code)
            if (instrumentRepository.findByCode(id) != null) {
                continue
            }
            instrumentRepository.save(instrument.toEntity())
        }
    }

    @Transactional
    override fun remove(instrumentId: InstrumentId) {
        val entity = instrumentRepository.findByCode(instrumentId) ?: return
        if (!entity.watched) {
            return
        }
        entity.watched = false
        instrumentRepository.save(entity)
    }
}
