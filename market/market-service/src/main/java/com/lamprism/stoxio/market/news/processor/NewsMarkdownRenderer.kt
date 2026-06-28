package com.lamprism.stoxio.market.news.processor

import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/**
 * Renders a news article body subtree into clean Markdown.
 *
 * @author RollW
 */
object NewsMarkdownRenderer {

    private const val RENDER_IMAGES = false

    fun render(root: Element): String {
        val builder = StringBuilder()
        renderChildren(root, builder)
        return normalize(builder.toString())
    }

    private fun renderChildren(element: Element, builder: StringBuilder) {
        element.childNodes().forEach { child -> renderNode(child, builder) }
    }

    private fun renderNode(node: Node, builder: StringBuilder) {
        if (node is TextNode) {
            builder.append(escapeInline(node.text()))
            return
        }
        if (node is Element) {
            renderElement(node, builder)
        }
    }

    private fun renderElement(element: Element, builder: StringBuilder) {
        when (element.tagName().lowercase()) {
            "p", "div", "section", "article" -> renderBlock(element, builder)
            "br" -> builder.append("\n")
            "h1", "h2", "h3", "h4", "h5", "h6" -> renderHeading(element, builder)
            "strong", "b" -> renderInlineWrap(element, builder, "**")
            "em", "i" -> renderInlineWrap(element, builder, "*")
            "a" -> renderLink(element, builder)
            "img" -> renderImage(element, builder)
            "ul", "ol" -> renderList(element, builder)
            "blockquote" -> renderBlockquote(element, builder)
            "table" -> renderTable(element, builder)
            else -> renderChildren(element, builder)
        }
    }

    private fun renderBlock(element: Element, builder: StringBuilder) {
        builder.append("\n\n")
        renderChildren(element, builder)
        builder.append("\n\n")
    }

    private fun renderHeading(element: Element, builder: StringBuilder) {
        val level = element.tagName().substring(1).toIntOrNull() ?: 1
        builder.append("\n\n")
        builder.append("#".repeat(level))
        builder.append(" ")
        renderChildren(element, builder)
        builder.append("\n\n")
    }

    private fun renderInlineWrap(element: Element, builder: StringBuilder, marker: String) {
        val inner = StringBuilder()
        renderChildren(element, inner)
        val text = inner.toString().trim()
        if (text.isEmpty()) {
            return
        }
        builder.append(marker)
        builder.append(text)
        builder.append(marker)
    }

    private fun renderLink(element: Element, builder: StringBuilder) {
        val inner = StringBuilder()
        renderChildren(element, inner)
        val text = inner.toString().trim()
        val href = element.attr("href").trim()
        if (text.isEmpty()) {
            return
        }
        if (href.isEmpty()) {
            builder.append(text)
            return
        }
        builder.append("[")
        builder.append(text)
        builder.append("](")
        builder.append(href)
        builder.append(")")
    }

    private fun renderImage(element: Element, builder: StringBuilder) {
        if (!RENDER_IMAGES) {
            return
        }
        val src = element.attr("src").trim()
        if (src.isEmpty()) {
            return
        }
        builder.append("\n\n![")
        builder.append(element.attr("alt").trim())
        builder.append("](")
        builder.append(src)
        builder.append(")\n\n")
    }

    private fun renderList(element: Element, builder: StringBuilder) {
        val ordered = element.tagName().equals("ol", ignoreCase = true)
        builder.append("\n\n")
        var index = 1
        element.children().forEach { item ->
            if (!item.tagName().equals("li", ignoreCase = true)) {
                return@forEach
            }
            val inner = StringBuilder()
            renderChildren(item, inner)
            val text = inner.toString().trim()
            if (text.isEmpty()) {
                return@forEach
            }
            if (ordered) {
                builder.append(index)
                builder.append(". ")
                index++
            } else {
                builder.append("- ")
            }
            builder.append(text)
            builder.append("\n")
        }
        builder.append("\n")
    }

    private fun renderBlockquote(element: Element, builder: StringBuilder) {
        val inner = StringBuilder()
        renderChildren(element, inner)
        val text = inner.toString().trim()
        if (text.isEmpty()) {
            return
        }
        builder.append("\n\n> ")
        builder.append(text.replace("\n", "\n> "))
        builder.append("\n\n")
    }

    private fun renderTable(element: Element, builder: StringBuilder) {
        val rows = element.select("tr").map { row ->
            row.children()
                .filter { it.tagName().equals("td", ignoreCase = true) || it.tagName().equals("th", ignoreCase = true) }
                .map { renderCell(it) }
        }.filter { it.isNotEmpty() }
        if (rows.isEmpty()) {
            return
        }
        val columns = rows.maxOf { it.size }
        builder.append("\n\n")
        rows.forEachIndexed { index, cells ->
            appendRow(builder, cells, columns)
            if (index == 0) {
                appendRow(builder, List(columns) { "---" }, columns)
            }
        }
        builder.append("\n")
    }

    private fun appendRow(builder: StringBuilder, cells: List<String>, columns: Int) {
        builder.append("| ")
        for (column in 0 until columns) {
            builder.append(cells.getOrElse(column) { "" })
            builder.append(" | ")
        }
        builder.append("\n")
    }

    private fun renderCell(element: Element): String {
        val inner = StringBuilder()
        renderChildren(element, inner)
        return collapseWhitespace(inner.toString().replace("|", "\\|")).trim()
    }

    private fun escapeInline(text: String): String {
        return text
            .replace("\\", "\\\\")
            .replace("*", "\\*")
            .replace("_", "\\_")
            .replace("`", "\\`")
    }

    private fun normalize(markdown: String): String {
        val lines = markdown.split("\n").map { it.trimEnd() }
        val result = StringBuilder()
        var blankRun = 0
        lines.forEach { line ->
            if (line.isEmpty()) {
                blankRun++
                if (blankRun <= 1) {
                    result.append("\n")
                }
            } else {
                blankRun = 0
                result.append(line)
                result.append("\n")
            }
        }
        return result.toString().trim()
    }

    private fun collapseWhitespace(text: String): String {
        val builder = StringBuilder()
        var previousWasSpace = false
        for (char in text) {
            if (char.isWhitespace()) {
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
}
