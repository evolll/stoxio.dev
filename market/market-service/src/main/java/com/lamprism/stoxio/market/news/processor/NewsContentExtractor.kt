package com.lamprism.stoxio.market.news.processor

import com.lamprism.stoxio.market.news.readability.Readability
import com.lamprism.stoxio.market.news.readability.ReadabilityReaderable
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.springframework.stereotype.Component

/**
 * Extracts readable article bodies from arbitrary news pages without source-specific clients.
 *
 * @author RollW
 */
@Component
class NewsContentExtractor {

    fun extract(html: String, baseUri: String): String? {
        val document = runCatching { Jsoup.parse(html, baseUri) }.getOrNull() ?: return null
        document.select(NOISE_SELECTOR).forEach { it.remove() }
        return extractByReadability(document)
            ?: extractByReadabilityScore(document)
            ?: extractBySemanticSelector(document)
            ?: extractByTextDensity(document.body())
    }

    fun fallbackText(raw: String): String {
        if (raw.isBlank()) {
            return ""
        }
        if (looksLikeHtml(raw)) {
            return NewsTextNormalizer.collapseWhitespace(Jsoup.parse(raw).text()).trim()
        }
        return NewsTextNormalizer.collapseWhitespace(raw).trim()
    }

    private fun extractByReadability(document: Document): String? {
        val options = ReadabilityReaderable.Options(READERABLE_MIN_SCORE, READERABLE_MIN_CONTENT_LENGTH)
        if (!ReadabilityReaderable.isProbablyReaderable(document, options)) {
            return null
        }
        val result = runCatching {
            Readability(document.clone(), Readability.Options().charThreshold(MIN_READABILITY_TEXT_LENGTH)).parse()
        }.getOrNull() ?: return null
        if (result.textContent.trim().length < MIN_READABILITY_TEXT_LENGTH) {
            return null
        }
        val body = runCatching { Jsoup.parseBodyFragment(result.content, document.baseUri()).body() }
            .getOrNull()
            ?: return null
        return renderCandidate(body)
    }

    private fun extractByReadabilityScore(document: Document): String? {
        val scores = linkedMapOf<Element, Double>()
        for (paragraph in document.select("p, pre")) {
            val text = paragraph.text().trim()
            if (text.length < MIN_PARAGRAPH_LENGTH) {
                continue
            }
            val score = paragraphScore(text)
            addScore(scores, paragraph.parent(), score)
            addScore(scores, paragraph.parent()?.parent(), score / GRANDPARENT_SCORE_DIVISOR)
        }
        val best = scores
            .mapValues { (element, score) -> score * contentClassWeight(element) * (1.0 - linkDensity(element)) }
            .maxByOrNull { it.value }
            ?.key
            ?: return null
        return renderCandidate(best)
    }

    private fun extractBySemanticSelector(document: Document): String? {
        for (selector in CONTENT_SELECTORS) {
            val body = document.selectFirst(selector) ?: continue
            val markdown = renderCandidate(body)
            if (markdown != null) {
                return markdown
            }
        }
        return null
    }

    private fun extractByTextDensity(root: Element?): String? {
        if (root == null) {
            return null
        }
        val candidates = linkedMapOf<Element, Double>()
        for (paragraph in root.select("p")) {
            if (paragraph.text().trim().length < MIN_PARAGRAPH_LENGTH) {
                continue
            }
            var candidate: Element = paragraph
            repeat(MAX_PARENT_WALK) {
                val parent = candidate.parent()
                if (parent != null && parent != root) {
                    candidate = parent
                }
            }
            val paragraphCount = candidate.select("p").count { it.text().trim().length >= MIN_PARAGRAPH_LENGTH }
            if (paragraphCount < MIN_PARAGRAPH_COUNT) {
                continue
            }
            candidates[candidate] = densityScore(candidate)
        }
        val best = candidates.maxByOrNull { it.value }?.key ?: return null
        return renderCandidate(best)
    }

    private fun renderCandidate(element: Element): String? {
        val markdown = NewsMarkdownRenderer.render(element)
        return markdown.takeIf { it.length >= MIN_CONTENT_LENGTH }
    }

    private fun paragraphScore(text: String): Double {
        val punctuationCount = text.count { char -> char in CONTENT_PUNCTUATION }
        return BASE_PARAGRAPH_SCORE + punctuationCount + (text.length / PARAGRAPH_LENGTH_DIVISOR)
    }

    private fun addScore(scores: MutableMap<Element, Double>, element: Element?, score: Double) {
        if (element == null) {
            return
        }
        scores[element] = scores.getOrDefault(element, 0.0) + score
    }

    private fun densityScore(element: Element): Double {
        val textLength = element.text().length.coerceAtLeast(1)
        return textLength * (1.0 - linkDensity(element)) * contentClassWeight(element)
    }

    private fun linkDensity(element: Element): Double {
        val textLength = element.text().length.coerceAtLeast(1)
        return element.select("a").sumOf { it.text().length }.toDouble() / textLength
    }

    private fun contentClassWeight(element: Element): Double {
        val value = (element.className() + " " + element.id()).lowercase()
        if (NEGATIVE_SIGNALS.any { signal -> value.contains(signal) }) {
            return NEGATIVE_CLASS_WEIGHT
        }
        if (POSITIVE_SIGNALS.any { signal -> value.contains(signal) }) {
            return POSITIVE_CLASS_WEIGHT
        }
        return NEUTRAL_CLASS_WEIGHT
    }

    private fun looksLikeHtml(raw: String): Boolean {
        return raw.contains('<') && raw.contains('>')
    }

    companion object {
        private const val MIN_CONTENT_LENGTH = 40
        private const val MIN_READABILITY_TEXT_LENGTH = 120
        private const val READERABLE_MIN_SCORE = 8
        private const val READERABLE_MIN_CONTENT_LENGTH = 40
        private const val MIN_PARAGRAPH_LENGTH = 24
        private const val MIN_PARAGRAPH_COUNT = 2
        private const val MAX_PARENT_WALK = 4
        private const val BASE_PARAGRAPH_SCORE = 1.0
        private const val GRANDPARENT_SCORE_DIVISOR = 2.0
        private const val PARAGRAPH_LENGTH_DIVISOR = 120
        private const val NEGATIVE_CLASS_WEIGHT = 0.2
        private const val NEUTRAL_CLASS_WEIGHT = 1.0
        private const val POSITIVE_CLASS_WEIGHT = 1.35

        private val CONTENT_PUNCTUATION = setOf(',', '.', ';', ':', '，', '。', '；', '：', '！', '？')

        private val POSITIVE_SIGNALS = listOf(
            "article",
            "body",
            "content",
            "entry",
            "main",
            "post",
            "story",
            "text",
            "detail",
        )

        private val NEGATIVE_SIGNALS = listOf(
            "ad",
            "advert",
            "comment",
            "footer",
            "header",
            "nav",
            "promo",
            "recommend",
            "related",
            "share",
            "social",
            "sidebar",
            "subscribe",
        )

        private val CONTENT_SELECTORS = listOf(
            "#ContentBody",
            ".txtinfos",
            "#artibody",
            "#rm_txt_zw",
            "#detailContent",
            "#detail",
            ".article-body",
            ".article__body",
            ".story-body",
            ".story-body-text",
            "#story-body",
            ".post-content",
            ".post-body",
            ".entry-content",
            ".single-post",
            "#post_content",
            ".newsContent",
            ".article-content",
            ".Body",
            "#articleContent",
            ".detail-body",
            "#article",
            ".art_content",
            ".rm_txt_con",
            ".article",
            "article",
            "main",
            "#content",
            ".content",
            "[class*=article-body]",
            "[class*=article_body]",
            "[class*=story-body]",
            "[class*=post-content]",
            "[class*=entry-content]",
            "[class*=content-body]",
            "[class*=article-content]",
        )

        private const val NOISE_SELECTOR =
            "script, style, noscript, nav, header, footer, aside, form, iframe, figure, " +
                    ".ad, .ads, .advertisement, .newsletter, .related, .recommend, .share, .social, .subscribe, " +
                    ".editor, .author, .source, .statement, .disclaimer, .copyright, .app_download, .group-pic, " +
                    "ins.sinaads, [data-ad-pdps], [data-pop-position], [data-sudaclick*=ad], " +
                    "#article-botton-slide, #most_read, .top-banner"
    }
}
