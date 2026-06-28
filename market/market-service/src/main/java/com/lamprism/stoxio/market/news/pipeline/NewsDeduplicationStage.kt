package com.lamprism.stoxio.market.news.pipeline

import com.lamprism.stoxio.market.news.MarketNews
import kotlin.math.max
import kotlin.math.min
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * Collapses duplicate news by canonical URL first, then by conservative title similarity.
 *
 * @author RollW
 */
@Component
@Order(20)
class NewsDeduplicationStage : NewsPipelineStage {

    override fun process(items: List<MarketNews>, context: NewsPipelineContext): List<MarketNews> {
        val kept = mutableListOf<MarketNews>()
        for (item in items) {
            if (item.url.isNullOrBlank()) {
                continue
            }
            val duplicateIndex = kept.indexOfFirst { existing -> duplicates(existing, item) }
            if (duplicateIndex < 0) {
                kept.add(item)
            } else {
                kept[duplicateIndex] = prefer(kept[duplicateIndex], item)
            }
        }
        return kept
    }

    private fun duplicates(left: MarketNews, right: MarketNews): Boolean {
        if (sameUrl(left, right)) {
            return true
        }
        return similarTitle(left.title, right.title)
    }

    private fun sameUrl(left: MarketNews, right: MarketNews): Boolean {
        val leftUrl = left.url?.trim().orEmpty()
        val rightUrl = right.url?.trim().orEmpty()
        if (leftUrl.isEmpty() || rightUrl.isEmpty()) {
            return false
        }
        return leftUrl.equals(rightUrl, ignoreCase = true)
    }

    private fun similarTitle(left: String, right: String): Boolean {
        val normalizedLeft = normalizeTitle(left)
        val normalizedRight = normalizeTitle(right)
        if (min(normalizedLeft.length, normalizedRight.length) < MIN_TITLE_LENGTH) {
            return false
        }
        val score = jaroWinkler(normalizedLeft, normalizedRight)
        if (score < TITLE_SIMILARITY_THRESHOLD) {
            return false
        }
        if (hasDisjointNumbers(normalizedLeft, normalizedRight)) {
            return false
        }
        if (hasDifferentCjkEntity(score, normalizedLeft, normalizedRight)) {
            return false
        }
        return true
    }

    private fun normalizeTitle(title: String): String {
        val builder = StringBuilder()
        var previousWasSpace = true
        for (char in title.trim()) {
            if (char.isLetterOrDigit() || isCjk(char)) {
                builder.append(char.lowercaseChar())
                previousWasSpace = false
            } else if (!previousWasSpace) {
                builder.append(' ')
                previousWasSpace = true
            }
        }
        return builder.toString().trim()
    }

    private fun hasDisjointNumbers(left: String, right: String): Boolean {
        val leftNumbers = extractNumbers(left)
        val rightNumbers = extractNumbers(right)
        if (leftNumbers.isEmpty() || rightNumbers.isEmpty()) {
            return false
        }
        return leftNumbers.intersect(rightNumbers).isEmpty()
    }

    private fun extractNumbers(text: String): Set<String> {
        val numbers = mutableSetOf<String>()
        val current = StringBuilder()
        for (char in text) {
            if (char.isDigit()) {
                current.append(char)
            } else {
                flushNumber(numbers, current)
            }
        }
        flushNumber(numbers, current)
        return numbers
    }

    private fun flushNumber(numbers: MutableSet<String>, current: StringBuilder) {
        if (current.isEmpty()) {
            return
        }
        numbers.add(current.toString())
        current.clear()
    }

    private fun hasDifferentCjkEntity(score: Double, left: String, right: String): Boolean {
        if (score < ENTITY_GUARD_THRESHOLD) {
            return false
        }
        val leftPrefix = firstCjkChars(left, ENTITY_PREFIX_LENGTH)
        val rightPrefix = firstCjkChars(right, ENTITY_PREFIX_LENGTH)
        if (leftPrefix.length < ENTITY_PREFIX_LENGTH || rightPrefix.length < ENTITY_PREFIX_LENGTH) {
            return false
        }
        return leftPrefix != rightPrefix
    }

    private fun firstCjkChars(text: String, count: Int): String {
        val builder = StringBuilder()
        for (char in text) {
            if (isCjk(char)) {
                builder.append(char)
                if (builder.length == count) {
                    return builder.toString()
                }
            }
        }
        return builder.toString()
    }

    private fun prefer(left: MarketNews, right: MarketNews): MarketNews {
        val selected = when {
            sourcePriority(right) > sourcePriority(left) -> right
            sourcePriority(right) < sourcePriority(left) -> left
            right.publishedAt.isAfter(left.publishedAt) -> right
            else -> left
        }
        val fallback = if (selected === left) right else left
        if (selected.symbol != null || fallback.symbol == null) {
            return selected
        }
        return selected.copy(symbol = fallback.symbol)
    }

    private fun sourcePriority(item: MarketNews): Int {
        return when (item.source.substringBefore('/').lowercase()) {
            "xinhua" -> 100
            "people" -> 90
            "eastmoney" -> 80
            "sina" -> 70
            "rss" -> 60
            "finnhub" -> 50
            "googlenews" -> 40
            "sec" -> 30
            "gdelt" -> 20
            "yahoo" -> 10
            else -> 0
        }
    }

    private fun jaroWinkler(left: String, right: String): Double {
        if (left == right) {
            return 1.0
        }
        if (left.length < JARO_MIN_LENGTH || right.length < JARO_MIN_LENGTH) {
            return 0.0
        }
        val matchDistance = (max(left.length, right.length) / 2 - 1).coerceAtLeast(0)
        val leftMatches = BooleanArray(left.length)
        val rightMatches = BooleanArray(right.length)
        var matches = 0
        for (leftIndex in left.indices) {
            val start = max(0, leftIndex - matchDistance)
            val end = min(leftIndex + matchDistance + 1, right.length)
            for (rightIndex in start until end) {
                if (rightMatches[rightIndex] || left[leftIndex] != right[rightIndex]) {
                    continue
                }
                leftMatches[leftIndex] = true
                rightMatches[rightIndex] = true
                matches++
                break
            }
        }
        if (matches == 0) {
            return 0.0
        }
        val transpositions = transpositions(left, right, leftMatches, rightMatches)
        val jaro = (
                matches.toDouble() / left.length +
                        matches.toDouble() / right.length +
                        (matches - transpositions).toDouble() / matches
                ) / 3.0
        val prefix = commonPrefixLength(left, right).coerceAtMost(WINKLER_MAX_PREFIX)
        return jaro + prefix * WINKLER_PREFIX_SCALE * (1.0 - jaro)
    }

    private fun transpositions(
        left: String,
        right: String,
        leftMatches: BooleanArray,
        rightMatches: BooleanArray,
    ): Int {
        var rightIndex = 0
        var transpositions = 0
        for (leftIndex in left.indices) {
            if (!leftMatches[leftIndex]) {
                continue
            }
            while (!rightMatches[rightIndex]) {
                rightIndex++
            }
            if (left[leftIndex] != right[rightIndex]) {
                transpositions++
            }
            rightIndex++
        }
        return transpositions / 2
    }

    private fun commonPrefixLength(left: String, right: String): Int {
        val maxLength = min(left.length, right.length)
        for (index in 0 until maxLength) {
            if (left[index] != right[index]) {
                return index
            }
        }
        return maxLength
    }

    private fun isCjk(char: Char): Boolean {
        return char in '\u4e00'..'\u9fff'
    }

    companion object {
        private const val MIN_TITLE_LENGTH = 8
        private const val JARO_MIN_LENGTH = 4
        private const val TITLE_SIMILARITY_THRESHOLD = 0.85
        private const val ENTITY_GUARD_THRESHOLD = 0.88
        private const val ENTITY_PREFIX_LENGTH = 2
        private const val WINKLER_MAX_PREFIX = 4
        private const val WINKLER_PREFIX_SCALE = 0.1
    }
}
