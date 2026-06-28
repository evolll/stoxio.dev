package com.lamprism.stoxio.market.collector.board

import com.lamprism.stoxio.market.board.BoardType
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parser for Sina Finance board nodes and board member payloads.
 *
 * @author RollW
 */
@Component
class SinaBoardParser(
    private val objectMapper: ObjectMapper,
) {

    fun parseNodes(body: String): List<SinaBoardNode> {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return emptyList()
        val nodes = LinkedHashMap<String, SinaBoardNode>()
        collectNodes(root, nodes)
        return nodes.values.toList()
    }

    fun containsStock(body: String, stockCode: String): Boolean {
        return parseStockCodes(body).contains(stockCode.trim())
    }

    fun parseStockCodes(body: String): Set<String> {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return emptySet()
        if (!root.isArray) {
            return emptySet()
        }
        val codes = LinkedHashSet<String>()
        root.forEach { node ->
            val code = node.path("code").asString("").trim()
            if (code.isNotEmpty()) {
                codes.add(code)
                return@forEach
            }
            val symbol = node.path("symbol").asString("").trim()
            if (symbol.length > STOCK_CODE_LENGTH) {
                codes.add(symbol.takeLast(STOCK_CODE_LENGTH))
            }
        }
        return codes
    }

    private fun collectNodes(node: JsonNode, result: MutableMap<String, SinaBoardNode>) {
        if (!node.isArray) {
            return
        }
        // getHQNodes uses nested arrays. Leaf board nodes have the shape:
        // [displayName, "", nodeCode], while folder nodes keep children at index 1 and are traversed
        // recursively below.
        val name = node.path(0).asString("").trim()
        val code = node.path(2).asString("").trim()
        val type = boardTypeOf(code)
        if (name.isNotEmpty() && code.isNotEmpty() && type != null) {
            result.putIfAbsent(code, SinaBoardNode(name = name, code = code, type = type))
        }
        node.forEach { child ->
            if (child.isArray) {
                collectNodes(child, result)
            }
        }
    }

    private fun boardTypeOf(code: String): BoardType? {
        // Sina exposes board namespaces through node code prefixes, for example chgn_/gn_ concepts,
        // new_/sw*_/hangye_ industries, and diyu_ regions.
        if (isConceptNode(code)) {
            return BoardType.CONCEPT
        }
        if (isIndustryNode(code)) {
            return BoardType.INDUSTRY
        }
        if (code.startsWith("diyu_")) {
            return BoardType.GENERAL
        }
        return null
    }

    private fun isConceptNode(code: String): Boolean {
        return code.startsWith("chgn_") || code.startsWith("gn_")
    }

    private fun isIndustryNode(code: String): Boolean {
        return code.startsWith("new_") ||
                code.startsWith("hangye_") ||
                code.startsWith("sw_") ||
                code.startsWith("sw1_") ||
                code.startsWith("sw2_") ||
                code.startsWith("sw3_")
    }

    companion object {
        private const val STOCK_CODE_LENGTH = 6
    }
}
