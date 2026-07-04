package com.lamprism.stoxio.market.profile.collector.fund.cninfo

import com.lamprism.stoxio.market.profile.ClosedReason
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraints
import com.lamprism.stoxio.market.profile.SellStatus
import com.lamprism.stoxio.market.profile.TradeBuyClosedConstraints
import com.lamprism.stoxio.market.profile.TradeClosedConstraints
import com.lamprism.stoxio.market.profile.TradeOpenConstraints
import java.time.LocalDate

/**
 * Parses CNINFO fund disclosure text into trade constraint effective facts.
 *
 * @author RollW
 */
class CninfoFundTradeConstraintsParser {

    fun parse(announcement: CninfoFundAnnouncement, text: String): CninfoFundTradeConstraintsFact? {
        val sourceText = listOf(announcement.title, text)
            .filter { value -> value.isNotBlank() }
            .joinToString("\n")
        val effectiveDate = effectiveDateOf(sourceText) ?: return null
        val constraints = constraintsOf(sourceText) ?: return null
        return CninfoFundTradeConstraintsFact(effectiveDate, constraints, announcement.publishedAt)
    }

    private fun constraintsOf(text: String): InstrumentTradeConstraints? {
        val buyAffected = containsAny(text, BUY_TEXTS)
        val sellAffected = containsAny(text, SELL_TEXTS)
        if (!buyAffected && !sellAffected) {
            return null
        }
        return when (eventKindOf(text)) {
            EventKind.SUSPEND -> suspendedConstraints(buyAffected, sellAffected)
            EventKind.RESUME -> resumedConstraints(buyAffected, sellAffected)
            null -> null
        }
    }

    private fun resumedConstraints(buyAffected: Boolean, sellAffected: Boolean): InstrumentTradeConstraints? {
        if (buyAffected) {
            return TradeOpenConstraints(sellStatus = sellStatusForResume(sellAffected))
        }
        if (sellAffected) {
            return TradeBuyClosedConstraints(sellStatus = SellStatus.OPEN)
        }
        return null
    }

    private fun suspendedConstraints(buyAffected: Boolean, sellAffected: Boolean): InstrumentTradeConstraints? {
        if (buyAffected && sellAffected) {
            return TradeClosedConstraints(ClosedReason.SUSPENDED)
        }
        if (buyAffected) {
            return TradeBuyClosedConstraints(ClosedReason.SUSPENDED, SellStatus.UNKNOWN)
        }
        if (sellAffected) {
            return TradeOpenConstraints(sellStatus = SellStatus.CLOSED)
        }
        return null
    }

    private fun sellStatusForResume(sellAffected: Boolean): SellStatus {
        if (sellAffected) {
            return SellStatus.OPEN
        }
        return SellStatus.UNKNOWN
    }

    private fun effectiveDateOf(text: String): LocalDate? {
        for (marker in DATE_MARKERS) {
            val date = dateAfter(text, marker)
            if (date != null) {
                return date
            }
        }
        return firstDate(text)
    }

    private fun dateAfter(text: String, marker: String): LocalDate? {
        var searchStart = 0
        while (searchStart < text.length) {
            val markerIndex = text.indexOf(marker, searchStart)
            if (markerIndex < 0) {
                return null
            }
            val date = firstDate(text, markerIndex + marker.length)
            if (date != null) {
                return date
            }
            searchStart = markerIndex + marker.length
        }
        return null
    }

    private fun firstDate(text: String, startIndex: Int = 0): LocalDate? {
        var index = startIndex
        while (index < text.length) {
            val date = dateAt(text, index)
            if (date != null) {
                return date
            }
            index++
        }
        return null
    }

    private fun dateAt(text: String, startIndex: Int): LocalDate? {
        val year = numberBeforeMarker(text, startIndex, YEAR_MARKER) ?: return null
        val yearMarkerIndex = year.nextIndex
        val month = numberBeforeMarker(text, yearMarkerIndex, MONTH_MARKER) ?: return null
        val day = numberBeforeMarker(text, month.nextIndex, DAY_MARKER) ?: return null
        return runCatching { LocalDate.of(year.value, month.value, day.value) }.getOrNull()
    }

    private fun numberBeforeMarker(text: String, startIndex: Int, marker: Char): ParsedNumber? {
        val markerIndex = text.indexOf(marker, startIndex)
        if (markerIndex < 0) {
            return null
        }
        var numberStart = markerIndex - 1
        while (numberStart >= startIndex && text[numberStart].isDigit()) {
            numberStart--
        }
        if (numberStart == markerIndex - 1) {
            return null
        }
        val value = text.substring(numberStart + 1, markerIndex).toIntOrNull() ?: return null
        return ParsedNumber(value, markerIndex + 1)
    }

    private fun containsAny(text: String, candidates: List<String>): Boolean {
        return candidates.any { candidate -> text.contains(candidate) }
    }

    private fun eventKindOf(text: String): EventKind? {
        val headlineKind = eventKindIn(firstLine(text))
        if (headlineKind != null) {
            return headlineKind
        }
        return eventKindIn(text)
    }

    private fun firstLine(text: String): String {
        val lineEnd = text.indexOf('\n')
        if (lineEnd < 0) {
            return text
        }
        return text.substring(0, lineEnd)
    }

    private fun eventKindIn(text: String): EventKind? {
        val resumeIndex = firstIndexOfAny(text, RESUME_TEXTS)
        val suspendIndex = firstIndexOfAny(text, SUSPEND_TEXTS)
        if (resumeIndex < 0 && suspendIndex < 0) {
            return null
        }
        if (resumeIndex < 0) {
            return EventKind.SUSPEND
        }
        if (suspendIndex < 0) {
            return EventKind.RESUME
        }
        if (resumeIndex < suspendIndex) {
            return EventKind.RESUME
        }
        return EventKind.SUSPEND
    }

    private fun firstIndexOfAny(text: String, candidates: List<String>): Int {
        var result = -1
        for (candidate in candidates) {
            val index = text.indexOf(candidate)
            if (index < 0) {
                continue
            }
            if (result < 0 || index < result) {
                result = index
            }
        }
        return result
    }

    private data class ParsedNumber(
        val value: Int,
        val nextIndex: Int,
    )

    private enum class EventKind {
        SUSPEND,
        RESUME,
    }

    companion object {
        private const val YEAR_MARKER = '年'
        private const val MONTH_MARKER = '月'
        private const val DAY_MARKER = '日'
        private val DATE_MARKERS = listOf(
            "暂停申购起始日",
            "暂停赎回起始日",
            "恢复申购日",
            "恢复赎回日",
            "恢复办理日",
            "开始办理日",
            "开放日常申购、赎回业务的日期",
            "起始日",
            "恢复日",
            "暂停日",
            "开放日",
            "自",
        )
        private val SUSPEND_TEXTS = listOf(
            "暂停",
            "停止",
        )
        private val RESUME_TEXTS = listOf(
            "恢复",
            "开放日常",
            "开放申购",
            "开放赎回",
            "开始办理",
        )
        private val BUY_TEXTS = listOf(
            "申购",
            "认购",
            "定投",
            "定期定额投资",
        )
        private val SELL_TEXTS = listOf(
            "赎回",
        )
    }
}
