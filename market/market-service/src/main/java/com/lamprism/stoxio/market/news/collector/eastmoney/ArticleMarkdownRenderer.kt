package com.lamprism.stoxio.market.news.collector.eastmoney

import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/**
 * Renders a news article's HTML body subtree into clean Markdown.
 *
 * Scope is deliberately narrow: news bodies use a small set of block and inline tags (paragraphs,
 * headings, emphasis, links, images, lists, blockquotes, line breaks). Anything else degrades to
 * its text content. This is a plain helper, not a Spring bean, since it is a pure transformation
 * with no collaborators.
 *
 * Walking a real DOM (parsed upstream via jsoup) rather than slicing strings is what makes nested
 * containers survive: a paragraph wrapped in several `div`s is walked to its text instead of being
 * cut at the first closing tag.
 *
 * @author RollW
 */
object ArticleMarkdownRenderer {

    /**
     * Whether article images are kept in the rendered body. Off by default: news bodies embed many
     * decorative or low-value images (charts already shown elsewhere, source watermarks, tracking
     * pixels) that add weight without informing the reader, and the detail page reads better as clean
     * text. Flip to true to restore image rendering without touching call sites.
     */
    private const val RENDER_IMAGES = false

    /**
     * Renders the children of [root] as Markdown, collapsing the blank-line runs that nested block
     * elements tend to produce.
     */
    fun render(root: Element): String {
        val builder = StringBuilder()
        renderChildren(root, builder)
        return normalize(builder.toString())
    }

    private fun renderChildren(element: Element, builder: StringBuilder) {
        element.childNodes().forEach { child ->
            renderNode(child, builder)
        }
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
            "p", "div", "section", "article" -> {
                renderBlock(element, builder)
            }

            "br" -> {
                builder.append("\n")
            }

            "h1", "h2", "h3", "h4", "h5", "h6" -> {
                renderHeading(element, builder)
            }

            "strong", "b" -> {
                renderInlineWrap(element, builder, "**")
            }

            "em", "i" -> {
                renderInlineWrap(element, builder, "*")
            }

            "a" -> {
                renderLink(element, builder)
            }

            "img" -> {
                renderImage(element, builder)
            }

            "ul", "ol" -> {
                renderList(element, builder)
            }

            "blockquote" -> {
                renderBlockquote(element, builder)
            }

            "table" -> {
                renderTable(element, builder)
            }

            else -> {
                // Unknown wrappers contribute only their content, so styling tags never leak.
                renderChildren(element, builder)
            }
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
        val alt = element.attr("alt").trim()
        builder.append("\n\n![")
        builder.append(alt)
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
                builder.append("$index. ")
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

    /**
     * Renders an HTML table as a GitHub-flavored Markdown table. Without this a table would fall into
     * the generic-wrapper branch and collapse every cell into one unreadable run of text (headers,
     * rows and numbers all concatenated with no separator). Rows are collected from any nested
     * `tr` (covering an optional `thead`/`tbody`), the first row becomes the header with the required
     * delimiter line, and a ragged row is padded so the column count stays consistent. A table with no
     * cells contributes nothing.
     */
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

    /**
     * Renders a single cell's subtree to inline Markdown: a cell cannot contain raw newlines or
     * unescaped pipes without breaking the table, so block-level whitespace is collapsed to single
     * spaces and pipes are escaped.
     */
    private fun renderCell(element: Element): String {
        val inner = StringBuilder()
        renderChildren(element, inner)
        return inner.toString()
            .replace("|", "\\|")
            .replace("\\s+".toRegex(), " ")
            .trim()
    }

    /**
     * Escapes the Markdown control characters that would otherwise be interpreted inside body text.
     */
    private fun escapeInline(text: String): String {
        return text
            .replace("\\", "\\\\")
            .replace("*", "\\*")
            .replace("_", "\\_")
            .replace("`", "\\`")
    }

    /**
     * Collapses runs of blank lines to at most one, trims trailing spaces on each line, and trims
     * the whole document, so the nested-block rendering does not leave large gaps.
     */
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
}
