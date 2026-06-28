package com.lamprism.stoxio.market.news.pipeline

import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.processor.NewsTextNormalizer
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * Keeps only readable, article-like news after content enrichment.
 *
 * @author RollW
 */
@Component
@Order(50)
class NewsContentQualityStage : NewsPipelineStage {

    override fun process(items: List<MarketNews>, context: NewsPipelineContext): List<MarketNews> {
        return items.filter { item -> isReadableNews(item) }
    }

    private fun isReadableNews(item: MarketNews): Boolean {
        val title = normalizeText(item.title)
        val content = normalizeText(item.content)
        if (title.length < MIN_TITLE_LENGTH || content.isEmpty()) {
            return false
        }
        if (looksPromotional(title, content)) {
            return false
        }
        if (content.length >= MIN_FULL_BODY_LENGTH) {
            return hasEnoughCharacterVariety(content)
        }
        if (trustedSummarySource(item) && content.length >= MIN_TRUSTED_SUMMARY_LENGTH) {
            return hasEnoughCharacterVariety(content)
        }
        return false
    }

    private fun looksPromotional(title: String, content: String): Boolean {
        val text = "$title $content"
        if (PROMOTIONAL_PHRASES.any { phrase -> text.contains(phrase, ignoreCase = true) }) {
            return true
        }
        val callToActionCount = CALL_TO_ACTION_TERMS.count { term -> text.contains(term, ignoreCase = true) }
        return callToActionCount >= CALL_TO_ACTION_THRESHOLD
    }

    private fun trustedSummarySource(item: MarketNews): Boolean {
        return when (item.source.substringBefore('/').lowercase()) {
            "finnhub", "yahoo", "sec" -> true
            else -> false
        }
    }

    private fun hasEnoughCharacterVariety(content: String): Boolean {
        val meaningful = content.filter { char -> char.isLetterOrDigit() || NewsTextNormalizer.isCjk(char) }
        if (meaningful.length < MIN_MEANINGFUL_CHARS) {
            return false
        }
        val unique = meaningful.toSet().size
        return unique.toDouble() / meaningful.length >= MIN_UNIQUE_RATIO
    }

    private fun normalizeText(text: String): String {
        return NewsTextNormalizer.collapseWhitespace(text.trim())
    }

    companion object {
        private const val MIN_TITLE_LENGTH = 6
        private const val MIN_FULL_BODY_LENGTH = 120
        private const val MIN_TRUSTED_SUMMARY_LENGTH = 40
        private const val MIN_MEANINGFUL_CHARS = 32
        private const val MIN_UNIQUE_RATIO = 0.08
        private const val CALL_TO_ACTION_THRESHOLD = 2

        private val PROMOTIONAL_PHRASES = listOf(
            "安全快捷有保障",
            "MACD金叉",
            "金叉信号",
            "open an account",
            "download app",
        )

        private val CALL_TO_ACTION_TERMS = listOf(
            "开户",
            "加微信",
            "配资",
            "荐股",
            "牛股",
            "黑马",
            "模拟交易",
            "客户端",
            "subscribe",
            "sign up",
        )
    }
}
