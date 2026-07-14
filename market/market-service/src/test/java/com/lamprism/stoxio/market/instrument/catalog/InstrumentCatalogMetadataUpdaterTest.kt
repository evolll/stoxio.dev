package com.lamprism.stoxio.market.instrument.catalog

import com.lamprism.stoxio.market.instrument.InstrumentCatalogEvidence
import com.lamprism.stoxio.market.instrument.InstrumentCatalogStatus
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Guards source observation and aggregate instrument lifecycle transitions.
 *
 * @author RollW
 */
class InstrumentCatalogMetadataUpdaterTest {

    private val updater = InstrumentCatalogMetadataUpdater()

    @Test
    fun `requires three complete misses before marking unverified`() {
        var metadata = updater.observe(
            InstrumentCatalogMetadata(),
            SOURCE,
            InstrumentCatalogEvidence.PRESENT,
            OBSERVED_AT,
        )
        repeat(2) {
            metadata = updater.markMissing(metadata, SOURCE, OBSERVED_AT.plusSeconds(it + 1L))
        }

        assertEquals(
            InstrumentCatalogStatus.ACTIVE,
            updater.aggregateStatus(InstrumentCatalogStatus.ACTIVE, metadata),
        )

        metadata = updater.markMissing(metadata, SOURCE, OBSERVED_AT.plusSeconds(3))

        assertEquals(
            InstrumentCatalogStatus.UNVERIFIED,
            updater.aggregateStatus(InstrumentCatalogStatus.ACTIVE, metadata),
        )
    }

    @Test
    fun `preserves explicit inactive evidence until the source reports presence`() {
        var metadata = updater.observe(
            InstrumentCatalogMetadata(),
            SOURCE,
            InstrumentCatalogEvidence.INACTIVE,
            OBSERVED_AT,
        )

        metadata = updater.markMissing(metadata, SOURCE, OBSERVED_AT.plusSeconds(1))

        assertEquals(
            InstrumentCatalogStatus.INACTIVE,
            updater.aggregateStatus(InstrumentCatalogStatus.ACTIVE, metadata),
        )

        metadata = updater.observe(metadata, SOURCE, InstrumentCatalogEvidence.PRESENT, OBSERVED_AT.plusSeconds(2))

        assertEquals(
            InstrumentCatalogStatus.ACTIVE,
            updater.aggregateStatus(InstrumentCatalogStatus.INACTIVE, metadata),
        )
    }

    companion object {
        private const val SOURCE = "catalog-source"
        private val OBSERVED_AT: Instant = Instant.parse("2026-07-14T12:00:00Z")
    }
}
