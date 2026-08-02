package com.lamprism.stoxio.market.instrument

import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.instrument.persistence.InstrumentRepository
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service

/**
 * Default instrument catalog registry.
 *
 * @author RollW
 */
@Service
class InstrumentRegistryImpl(
    private val instrumentRepository: InstrumentRepository,
    private val instrumentDiscovery: InstrumentDiscovery,
) : InstrumentRegistry {

    override fun find(id: InstrumentId): Instrument? {
        return instrumentRepository.findByCode(id)?.toInstrument()
    }

    override fun findAll(ids: Collection<InstrumentId>): Map<String, Instrument> {
        return instrumentRepository.findByCodes(ids)
            .associate { entity -> entity.code.canonical to entity.toInstrument() }
    }

    override fun register(id: InstrumentId): Instrument? {
        find(id)?.let { return it }
        val discovered = discover(id) ?: return null
        recordObserved(id, discovered.name)
        return find(id) ?: discovered
    }

    override fun recordObserved(id: InstrumentId, name: String?) {
        runCatching { instrumentRepository.upsertName(id, name) }
            .onFailure { cause ->
                log.debug(
                    "Instrument auto-ingest skipped for {}: {}",
                    id.canonical,
                    cause.message
                )
            }
    }

    override fun recordObservedAll(ids: Collection<InstrumentId>) {
        val uniqueIds = ids.distinctBy { id -> id.canonical }
        if (uniqueIds.isEmpty()) {
            return
        }
        runCatching { instrumentRepository.upsertNames(uniqueIds) }
            .onFailure { cause ->
                if (cause is DataIntegrityViolationException) {
                    uniqueIds.forEach { id -> recordObserved(id, null) }
                } else {
                    log.debug(
                        "Batch instrument auto-ingest skipped for {} ids: {}",
                        uniqueIds.size,
                        cause.message,
                    )
                }
            }
    }

    private fun discover(id: InstrumentId): Instrument? {
        val matches = runCatching {
            instrumentDiscovery.search(id.code, id.type, id.region, 0, DISCOVERY_LIMIT)
        }.onFailure { cause ->
            log.warn("Instrument discovery lookup failed for {}: {}", id.canonical, cause.message)
        }.getOrDefault(emptyList())
        return matches.firstOrNull { candidate ->
            candidate.code.equals(id.code, ignoreCase = true) &&
                    candidate.type == id.type &&
                    candidate.region == id.region
        }
    }

    companion object {
        private val log = LoggerFactory.getLogger(InstrumentRegistryImpl::class.java)
        private const val DISCOVERY_LIMIT = 20
    }
}
