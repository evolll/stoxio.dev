package com.lamprism.stoxio.market.board.identity

import org.springframework.stereotype.Component

/**
 * Default board-name normalizer.
 *
 * @author RollW
 */
@Component
class BoardNameNormalizerImpl : BoardNameNormalizer {

    override fun normalize(name: String): String {
        val trimmed = name.trim()
        var normalized = trimmed
        var changed = true
        while (changed) {
            changed = false
            for (suffix in GENERIC_SUFFIXES) {
                if (normalized.length > suffix.length && normalized.endsWith(suffix)) {
                    normalized = normalized.substring(0, normalized.length - suffix.length).trim()
                    changed = true
                    break
                }
            }
        }
        return normalized.ifEmpty { trimmed }
    }

    companion object {
        private val GENERIC_SUFFIXES = listOf(
            "\u677f\u5757",
            "\u6982\u5ff5",
            "\u884c\u4e1a",
        )
    }
}
