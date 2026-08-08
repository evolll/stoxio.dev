package com.lamprism.stoxio.market.profile.collector.fund.sina

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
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
 * Collects fund trade constraints from Sina Finance.
 *
 * @author RollW
 */
@Service
@Order(50)
class SinaFundProfileCollectorImpl(
    private val client: SinaFundProfileClient,
    private val clock: Clock,
) : InstrumentProfileCollector {

    private val parser = SinaFundProfileParser()

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(
        instrumentType: InstrumentType,
        region: Region,
        profileType: InstrumentProfileType,
    ): Boolean {
        return instrumentType == InstrumentType.FUND &&
                region == Region.CN &&
                profileType == InstrumentProfileType.TRADE_CONSTRAINTS
    }

    override fun collect(
        instrumentId: InstrumentId,
        profileType: InstrumentProfileType,
        collectedDate: LocalDate,
        context: SourceRequestContext?,
    ): CollectedInstrumentProfile? {
        val dealRule = client.getDealRule(instrumentId.code, context)
        val payload = parser.parseDealRule(dealRule)
            ?: parser.parseTradeConstraints(client.getProfilePage(instrumentId.code, context))
            ?: return null
        return CollectedInstrumentProfile(
            type = profileType,
            effectiveDate = collectedDate,
            payload = payload,
            collectedAt = Instant.now(clock),
        )
    }

    companion object {
        private const val SOURCE_NAME = "sina-fund-profile"
    }
}
