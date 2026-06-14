package com.lamprism.stoxio.market.service

import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.WatchlistService
import com.lamprism.stoxio.market.persistence.InstrumentEntity.Companion.toEntity
import com.lamprism.stoxio.market.persistence.InstrumentRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Default watchlist backed by the instrument table. Each add is idempotent: re-adding an instrument
 * with the same canonical id returns the stored entry without modification.
 *
 * Instruments are keyed by their canonical id ("TYPE.code"), so the same code can coexist across
 * types (for example a stock and an index sharing a numeric code) without collision.
 *
 * @author RollW
 */
@Service
class WatchlistServiceImpl(
    private val instrumentRepository: InstrumentRepository,
) : WatchlistService {

    override fun listAll(): List<Instrument> =
        instrumentRepository.findAllInstruments().map { it.toInstrument() }

    @Transactional
    override fun add(instrument: Instrument): Instrument {
        val canonical = InstrumentId.of(instrument.type, instrument.code).canonical
        val existing = instrumentRepository.findByCode(canonical)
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
    override fun markWatched(instrumentId: String, type: InstrumentType, name: String) {
        val canonical = InstrumentId.parse(instrumentId).canonical
        val existing = instrumentRepository.findByCode(canonical)
        if (existing != null) {
            if (!existing.watched) {
                existing.watched = true
                instrumentRepository.save(existing)
            }
            return
        }
        val instrument = Instrument(code = InstrumentId.parse(canonical).code, name = name, type = type)
        instrumentRepository.save(instrument.toEntity().also { it.watched = true })
    }

    @Transactional
    override fun landDiscovered(instruments: List<Instrument>) {
        for (instrument in instruments) {
            val canonical = InstrumentId.of(instrument.type, instrument.code).canonical
            if (instrumentRepository.findByCode(canonical) != null) {
                continue
            }
            instrumentRepository.save(instrument.toEntity())
        }
    }

    @Transactional
    override fun remove(symbol: String) {
        val canonical = canonicalOf(symbol) ?: return
        val entity = instrumentRepository.findByCode(canonical) ?: return
        instrumentRepository.delete(entity)
    }

    /**
     * Resolves the stored canonical code for an input that may be a canonical id or a bare code.
     * A bare code is matched against stored instruments since the type cannot be inferred from it
     * alone.
     */
    private fun canonicalOf(symbol: String): String? {
        val parsed = runCatching { InstrumentId.parse(symbol) }.getOrNull()
        if (parsed != null) {
            return parsed.canonical
        }
        return instrumentRepository.findAllInstruments()
            .map { it.code }
            .firstOrNull { InstrumentId.parse(it).code == symbol }
    }
}
