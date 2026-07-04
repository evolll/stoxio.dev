package com.lamprism.stoxio.market.profile.collector.fund.cninfo

import java.time.Instant
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses CNINFO fund announcement search responses.
 *
 * @author RollW
 */
class CninfoFundAnnouncementParser(
    private val objectMapper: ObjectMapper,
) {

    fun parse(body: String, code: String): List<CninfoFundAnnouncement> {
        val announcements = runCatching { objectMapper.readTree(body) }
            .getOrNull()
            ?.path(ANNOUNCEMENTS_FIELD)
            ?: return emptyList()
        if (!announcements.isArray) {
            return emptyList()
        }
        return announcements.mapNotNull { node -> parseAnnouncement(node, code) }
    }

    private fun parseAnnouncement(node: JsonNode, code: String): CninfoFundAnnouncement? {
        val secCode = node.path(SEC_CODE_FIELD).asString("").trim()
        if (secCode != code) {
            return null
        }
        val title = node.path(TITLE_FIELD).asString("").trim()
        val adjunctUrl = node.path(ADJUNCT_URL_FIELD).asString("").trim()
        if (title.isEmpty() || adjunctUrl.isEmpty()) {
            return null
        }
        return CninfoFundAnnouncement(
            secCode = secCode,
            title = title,
            adjunctUrl = adjunctUrl,
            publishedAt = publishedAt(node.path(TIME_FIELD).asLong(0L)),
        )
    }

    private fun publishedAt(epochMillis: Long): Instant {
        if (epochMillis <= 0L) {
            return Instant.EPOCH
        }
        return Instant.ofEpochMilli(epochMillis)
    }

    companion object {
        private const val ANNOUNCEMENTS_FIELD = "announcements"
        private const val SEC_CODE_FIELD = "secCode"
        private const val TITLE_FIELD = "announcementTitle"
        private const val ADJUNCT_URL_FIELD = "adjunctUrl"
        private const val TIME_FIELD = "announcementTime"
    }
}
