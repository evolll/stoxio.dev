package com.lamprism.stoxio.market.news.processor

/**
 * Small text normalization utilities shared by the news collection pipeline.
 *
 * @author RollW
 */
object NewsTextNormalizer {

    fun collapseWhitespace(text: String): String {
        val builder = StringBuilder()
        var previousWasSpace = false
        for (char in text) {
            if (char.isWhitespace() || char == '\u3000') {
                if (!previousWasSpace) {
                    builder.append(' ')
                    previousWasSpace = true
                }
            } else {
                builder.append(char)
                previousWasSpace = false
            }
        }
        return builder.toString()
    }

    fun isCjk(char: Char): Boolean {
        return char in '\u4e00'..'\u9fff'
    }
}
