package com.lamprism.stoxio.market.news.processor

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

/**
 * Extracts source-site publication time from article metadata.
 *
 * @author RollW
 */
class NewsPublishedTimeExtractor {

    fun extract(html: String, baseUri: String): Instant? {
        val document = runCatching { Jsoup.parse(html, baseUri) }.getOrNull() ?: return null
        return extract(document)
    }

    fun extract(document: Document): Instant? {
        for (selector in METADATA_SELECTORS) {
            val value = document.selectFirst(selector)?.attr("content")?.trim()
            val parsed = parse(value)
            if (parsed != null) {
                return parsed
            }
        }
        for (selector in TIME_SELECTORS) {
            val value = document.selectFirst(selector)?.attr("datetime")?.trim()
            val parsed = parse(value)
            if (parsed != null) {
                return parsed
            }
        }
        return null
    }

    private fun parse(raw: String?): Instant? {
        if (raw.isNullOrBlank()) {
            return null
        }
        val value = raw.trim()
        return parseInstant(value)
            ?: parseOffsetDateTime(value)
            ?: parseLocalDateTime(value)
            ?: parseLocalDate(value)
    }

    private fun parseInstant(value: String): Instant? {
        return runCatching { Instant.parse(value) }.getOrNull()
    }

    private fun parseOffsetDateTime(value: String): Instant? {
        for (formatter in OFFSET_FORMATTERS) {
            val instant = runCatching { OffsetDateTime.parse(value, formatter).toInstant() }.getOrNull()
            if (instant != null) {
                return instant
            }
        }
        return null
    }

    private fun parseLocalDateTime(value: String): Instant? {
        for (formatter in LOCAL_DATE_TIME_FORMATTERS) {
            val instant = runCatching { LocalDateTime.parse(value, formatter).toInstant(DEFAULT_OFFSET) }.getOrNull()
            if (instant != null) {
                return instant
            }
        }
        return null
    }

    private fun parseLocalDate(value: String): Instant? {
        val date = runCatching { LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE) }.getOrNull()
            ?: return null
        return date.atStartOfDay().toInstant(DEFAULT_OFFSET)
    }

    companion object {
        private val DEFAULT_OFFSET = ZoneOffset.UTC

        private val METADATA_SELECTORS = listOf(
            "meta[property=article:published_time]",
            "meta[property=og:published_time]",
            "meta[name=published_time]",
            "meta[name=publishdate]",
            "meta[name=pubdate]",
            "meta[name=date]",
            "meta[itemprop=datePublished]",
        )

        private val TIME_SELECTORS = listOf(
            "time[datetime]",
            "[itemprop=datePublished][datetime]",
        )

        private val OFFSET_FORMATTERS = listOf(
            DateTimeFormatter.ISO_OFFSET_DATE_TIME,
            DateTimeFormatter.RFC_1123_DATE_TIME.withLocale(Locale.ENGLISH),
        )

        private val LOCAL_DATE_TIME_FORMATTERS = listOf(
            DateTimeFormatter.ISO_LOCAL_DATE_TIME,
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
        )
    }
}
