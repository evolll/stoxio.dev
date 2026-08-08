package com.lamprism.stoxio.market.profile.collector.futures.sina

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.profile.InstrumentContractSpecProfile
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import com.lamprism.stoxio.market.profile.collector.CollectedInstrumentProfile
import com.lamprism.stoxio.market.profile.collector.InstrumentProfileCollector
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * Collects domestic futures contract specifications from Sina Finance.
 *
 * @author RollW
 */
@Service
@Order(20)
class SinaFuturesContractSpecCollectorImpl(
    private val client: SinaFuturesContractSpecClient,
    private val clock: Clock,
) : InstrumentProfileCollector {

    private val parser = SinaFuturesContractSpecParser()

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(
        instrumentType: InstrumentType,
        region: Region,
        profileType: InstrumentProfileType,
    ): Boolean {
        return instrumentType == InstrumentType.FUTURES &&
                region == Region.CN &&
                profileType == InstrumentProfileType.CONTRACT_SPEC
    }

    override fun collect(
        instrumentId: InstrumentId,
        profileType: InstrumentProfileType,
        collectedDate: LocalDate,
        context: SourceRequestContext?,
    ): CollectedInstrumentProfile? {
        val spec = parser.parse(client.getContractPage(instrumentId.code, context)) ?: return null
        return CollectedInstrumentProfile(
            type = profileType,
            effectiveDate = collectedDate,
            payload = InstrumentContractSpecProfile(spec),
            collectedAt = Instant.now(clock),
        )
    }

    companion object {
        private const val SOURCE_NAME = "sina-futures-contract-spec"
    }
}
