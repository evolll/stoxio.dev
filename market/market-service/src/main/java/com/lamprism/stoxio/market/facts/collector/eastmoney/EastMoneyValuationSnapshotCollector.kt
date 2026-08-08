package com.lamprism.stoxio.market.facts.collector.eastmoney

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.market.facts.InstrumentSnapshot
import com.lamprism.stoxio.market.facts.InstrumentSnapshotType
import com.lamprism.stoxio.market.facts.ValuationSnapshotPayload
import com.lamprism.stoxio.market.facts.collector.InstrumentSnapshotCollector
import com.lamprism.stoxio.market.upstream.eastmoney.EastMoneyClient
import com.lamprism.stoxio.market.upstream.eastmoney.ExchangeResolver
import com.lamprism.stoxio.market.upstream.eastmoney.SecidResolver
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Collects PE(TTM), PB, and total market capitalization from EastMoney's quote detail payload.
 *
 * @author RollW
 */
@Service
@Order(30)
class EastMoneyValuationSnapshotCollector(
    private val client: EastMoneyClient,
    exchangeResolver: ExchangeResolver,
    private val objectMapper: ObjectMapper,
    private val clock: Clock,
) : InstrumentSnapshotCollector {

    private val secidResolver = SecidResolver(exchangeResolver)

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
        val response = client.getQuote(secidResolver.resolve(instrumentId), FIELDS, context)
        val data = objectMapper.readTree(response.body).path("data")
        if (data.isMissingNode || data.isNull) {
            return null
        }
        val currency = InstrumentCurrency.of(instrumentId.type, instrumentId.region)
        val payload = ValuationSnapshotPayload(
            source = SOURCE_NAME,
            peTtm = decimal(data, "f162"),
            pb = decimal(data, "f167"),
            marketCapitalization = decimal(data, "f116")?.let { amount -> Money.of(amount, currency) },
        )
        if (payload.peTtm == null && payload.pb == null && payload.marketCapitalization == null) {
            return null
        }
        val now = Instant.now(clock)
        return InstrumentSnapshot(
            instrumentId = instrumentId,
            type = type,
            observedAt = now,
            payload = payload,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
    }

    private fun decimal(data: JsonNode, field: String): BigDecimal? =
        data.path(field).asString("").trim().toBigDecimalOrNull()

    private companion object {
        private const val SOURCE_NAME = "eastmoney-valuation"
        private const val FIELDS = "f162,f167,f116"
        private val SUPPORTED_REGIONS = setOf(Region.CN, Region.HK, Region.US)
    }
}
