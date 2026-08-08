package com.lamprism.stoxio.market.profile.collector.fund.cninfo

import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.LocalDate

/**
 * Fetches CNINFO fund announcements and disclosure files.
 *
 * @author RollW
 */
interface CninfoFundAnnouncementClient {
    fun searchFundAnnouncements(
        keyword: String,
        startDate: LocalDate,
        endDate: LocalDate,
        limit: Int,
        context: SourceRequestContext? = null,
    ): String?

    fun download(adjunctUrl: String, context: SourceRequestContext? = null): ByteArray?
}
