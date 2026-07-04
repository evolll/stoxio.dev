package com.lamprism.stoxio.market.profile.collector.fund.cninfo

import java.time.LocalDate

/**
 * Fetches CNINFO fund announcements and disclosure files.
 *
 * @author RollW
 */
interface CninfoFundAnnouncementClient {
    fun searchFundAnnouncements(keyword: String, startDate: LocalDate, endDate: LocalDate, limit: Int): String?

    fun download(adjunctUrl: String): ByteArray?
}
