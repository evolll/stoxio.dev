package com.lamprism.stoxio.market.profile.collector.fund.cninfo

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraintsProfile
import com.lamprism.stoxio.market.profile.collector.CollectedInstrumentProfile
import com.lamprism.stoxio.market.profile.collector.InstrumentProfileHistoryCollector
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Collects historical fund trade constraints from CNINFO disclosures.
 *
 * @author RollW
 */
@Service
@Order(80)
class CninfoFundProfileHistoryCollectorImpl(
    private val client: CninfoFundAnnouncementClient,
    private val textExtractor: CninfoDisclosureTextExtractor,
    objectMapper: ObjectMapper,
    private val clock: Clock,
) : InstrumentProfileHistoryCollector {

    private val announcementParser = CninfoFundAnnouncementParser(objectMapper)
    private val tradeConstraintsParser = CninfoFundTradeConstraintsParser()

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
        startDate: LocalDate,
        endDate: LocalDate,
        context: SourceRequestContext?,
    ): List<CollectedInstrumentProfile> {
        val body = client.searchFundAnnouncements(
            keyword = instrumentId.code,
            startDate = startDate,
            endDate = endDate,
            limit = MAX_ANNOUNCEMENTS,
            context = context,
        ) ?: return emptyList()
        val collectedAt = Instant.now(clock)
        return announcementParser.parse(body, instrumentId.code)
            .mapNotNull { announcement -> tradeConstraintsFact(announcement, context) }
            .sortedWith(compareBy<CninfoFundTradeConstraintsFact> { it.effectiveDate }.thenByDescending { it.publishedAt })
            .distinctBy { fact -> fact.effectiveDate }
            .map { fact ->
                CollectedInstrumentProfile(
                    type = profileType,
                    effectiveDate = fact.effectiveDate,
                    payload = InstrumentTradeConstraintsProfile(fact.constraints),
                    collectedAt = collectedAt,
                )
            }
    }

    private fun tradeConstraintsFact(
        announcement: CninfoFundAnnouncement,
        context: SourceRequestContext?,
    ): CninfoFundTradeConstraintsFact? {
        val disclosureText = client.download(announcement.adjunctUrl, context)
            ?.let { bytes -> textExtractor.extract(bytes) }
            .orEmpty()
        return tradeConstraintsParser.parse(announcement, disclosureText)
    }

    companion object {
        private const val SOURCE_NAME = "cninfo-fund-profile-history"
        private const val MAX_ANNOUNCEMENTS = 50
    }
}
