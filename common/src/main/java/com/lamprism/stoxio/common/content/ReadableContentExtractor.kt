package com.lamprism.stoxio.common.content

/**
 * Extracts normalized readable content from an HTML document.
 *
 * @author RollW
 */
interface ReadableContentExtractor {

    fun extract(html: String, baseUri: String): String?

    fun fallbackText(raw: String): String
}
