package com.lamprism.stoxio.market.facts.collector.baidu

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.market.facts.InstrumentSnapshot
import com.lamprism.stoxio.market.facts.InstrumentSnapshotType
import com.lamprism.stoxio.market.facts.ValuationSnapshotPayload
import com.lamprism.stoxio.market.facts.collector.InstrumentSnapshotCollector
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.Instant
import java.time.ZoneOffset
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * Cross-market fallback valuation collector backed by dated Baidu valuation chart points.
 *
 * @author RollW
 */
@Service
@Order(40)
class BaiduValuationSnapshotCollector(
    private val client: BaiduValuationClient,
) : InstrumentSnapshotCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(instrumentId: InstrumentId, type: InstrumentSnapshotType): Boolean =
        instrumentId.type == InstrumentType.STOCK &&
                instrumentId.region in SUPPORTED_REGIONS &&
                type == InstrumentSnapshotType.VALUATION

    override fun collect(
        instrumentId: InstrumentId,
        type: InstrumentSnapshotType,
        context: SourceRequestContext?,
    ): InstrumentSnapshot? {
        val peTtm = client.latest(instrumentId.code, instrumentId.region, BaiduValuationMetric.PE_TTM, context)
        val pb = client.latest(instrumentId.code, instrumentId.region, BaiduValuationMetric.PB, context)
        val marketCapitalization = client.latest(
            instrumentId.code,
            instrumentId.region,
            BaiduValuationMetric.MARKET_CAPITALIZATION,
            context,
        )
        if (peTtm == null && pb == null && marketCapitalization == null) {
            return null
        }
        val observedAt = listOfNotNull(peTtm, pb, marketCapitalization)
            .minOf(BaiduValuationPoint::date)
            .atStartOfDay()
            .toInstant(ZoneOffset.UTC)
        val currency = InstrumentCurrency.of(instrumentId.type, instrumentId.region)
        return InstrumentSnapshot(
            instrumentId = instrumentId,
            type = type,
            observedAt = observedAt,
            payload = ValuationSnapshotPayload(
                source = SOURCE_NAME,
                peTtm = peTtm?.value,
                pb = pb?.value,
                marketCapitalization = marketCapitalization?.value?.let { value -> Money.of(value, currency) },
            ),
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
    }

    private companion object {
        private const val SOURCE_NAME = "baidu-valuation"
        private val SUPPORTED_REGIONS = setOf(Region.CN, Region.HK, Region.US)
    }
}
