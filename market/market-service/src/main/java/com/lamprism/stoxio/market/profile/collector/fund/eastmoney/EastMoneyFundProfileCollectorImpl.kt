package com.lamprism.stoxio.market.profile.collector.fund.eastmoney

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.profile.InstrumentProfilePayload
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
 * Collects fund trade constraints and fee schedules from EastMoney F10.
 *
 * @author RollW
 */
@Service
@Order(10)
class EastMoneyFundProfileCollectorImpl(
    private val client: EastMoneyFundProfileClient,
    private val clock: Clock,
) : InstrumentProfileCollector {

    private val parser = EastMoneyFundProfileParser()

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(
        instrumentType: InstrumentType,
        region: Region,
        profileType: InstrumentProfileType,
    ): Boolean {
        return instrumentType == InstrumentType.FUND &&
                region == Region.CN &&
                SUPPORTED_TYPES.contains(profileType)
    }

    override fun collect(
        instrumentId: InstrumentId,
        profileType: InstrumentProfileType,
        collectedDate: LocalDate,
        context: SourceRequestContext?,
    ): CollectedInstrumentProfile? {
        val body = client.getFeePage(instrumentId.code, context)
        val payload = payloadOf(profileType, body) ?: return null
        return CollectedInstrumentProfile(
            type = profileType,
            effectiveDate = collectedDate,
            payload = payload,
            collectedAt = Instant.now(clock),
        )
    }

    private fun payloadOf(profileType: InstrumentProfileType, body: String): InstrumentProfilePayload? {
        return when (profileType) {
            InstrumentProfileType.TRADE_CONSTRAINTS -> parser.parseTradeConstraints(body)
            InstrumentProfileType.FEE_SCHEDULE -> parser.parseFeeSchedule(body)
            InstrumentProfileType.CONTRACT_SPEC -> null
        }
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney-fund-profile"
        private val SUPPORTED_TYPES = setOf(
            InstrumentProfileType.TRADE_CONSTRAINTS,
            InstrumentProfileType.FEE_SCHEDULE,
        )
    }
}
