package com.lamprism.stoxio.market.board.classification

import com.lamprism.stoxio.market.board.BoardType
import org.springframework.core.io.ClassPathResource
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Reviewed board classification taxonomy and source aliases.
 *
 * @author RollW
 */
@Component
class BoardClassificationCatalog(
    private val objectMapper: ObjectMapper,
) {

    private val catalog: Catalog by lazy { loadCatalog() }

    fun boards(): List<BoardDefinition> =
        catalog.boards

    fun taxonomyVersion(): String =
        catalog.version

    fun boardByCode(code: String): BoardDefinition? =
        catalog.byCode[normalizedCode(code)]

    fun boardByAlias(provider: String, code: String): BoardDefinition? =
        catalog.byAlias[AliasKey(provider.trim().lowercase(), normalizedCode(code))]

    fun boardByDisplayName(displayName: String): BoardDefinition? =
        catalog.byDisplayName[displayName.trim()]

    fun boardBySic(sic: String): BoardDefinition? {
        val value = sic.trim().toIntOrNull() ?: return null
        return catalog.sicRanges.firstOrNull { range -> range.contains(value) }?.board
    }

    fun lineageOf(board: BoardDefinition): List<BoardDefinition> {
        val lineage = mutableListOf<BoardDefinition>()
        var current: BoardDefinition? = board
        while (current != null) {
            lineage.add(current)
            current = current.parentCode?.let { code -> boardByCode(code) }
        }
        return lineage.asReversed()
    }

    private fun loadCatalog(): Catalog {
        val root = ClassPathResource(RESOURCE_PATH).inputStream.use { input ->
            objectMapper.readTree(input)
        }
        val boards = normalizeHierarchy(readBoards(root.path("boards")))
        val byCode = boards.associateBy { board -> normalizedCode(board.code) }
        val byAlias = LinkedHashMap<AliasKey, BoardDefinition>()
        val sicRanges = mutableListOf<SicRange>()
        for (board in boards) {
            for (alias in board.aliases) {
                val key = AliasKey(alias.provider.trim().lowercase(), normalizedCode(alias.code))
                require(byAlias.putIfAbsent(key, board) == null) {
                    "Board taxonomy alias ${alias.provider}:${alias.code} must be unique."
                }
            }
            for (range in board.sicRanges) {
                sicRanges.add(SicRange(range.first, range.last, board))
            }
        }
        sicRanges.sortWith(
            compareByDescending<SicRange> { range -> range.board.level }
                .thenBy { range -> range.size() },
        )
        return Catalog(
            version = taxonomyVersion(root),
            boards = boards,
            byCode = byCode,
            byDisplayName = boards.associateBy(BoardDefinition::displayName),
            byAlias = byAlias,
            sicRanges = sicRanges,
        )
    }

    private fun normalizeHierarchy(boards: List<BoardDefinition>): List<BoardDefinition> {
        val byCode = LinkedHashMap<String, BoardDefinition>()
        val byName = LinkedHashMap<String, BoardDefinition>()
        for (board in boards) {
            require(byCode.putIfAbsent(normalizedCode(board.code), board) == null) {
                "Board taxonomy code ${board.code} must be unique."
            }
            require(byName.putIfAbsent(board.displayName, board) == null) {
                "Board taxonomy display name ${board.displayName} must be unique."
            }
        }
        val levels = HashMap<String, Int>()
        return boards.map { board ->
            board.copy(
                level = hierarchyLevel(board, byCode, levels, LinkedHashSet()),
            )
        }
    }

    private fun hierarchyLevel(
        board: BoardDefinition,
        byCode: Map<String, BoardDefinition>,
        levels: MutableMap<String, Int>,
        resolving: MutableSet<String>,
    ): Int {
        val code = normalizedCode(board.code)
        levels[code]?.let { level -> return level }
        check(resolving.add(code)) {
            "Board taxonomy hierarchy must not contain a cycle at ${board.code}."
        }
        val level = board.parentCode?.let { parentCode ->
            val parent = byCode[normalizedCode(parentCode)]
                ?: error("Board taxonomy parent $parentCode does not exist for ${board.code}.")
            hierarchyLevel(parent, byCode, levels, resolving) + 1
        } ?: ROOT_LEVEL
        resolving.remove(code)
        levels[code] = level
        return level
    }

    private fun readBoards(node: JsonNode): List<BoardDefinition> {
        if (!node.isArray) {
            return emptyList()
        }
        val boards = mutableListOf<BoardDefinition>()
        for (board in node) {
            readBoardTree(board, null, ROOT_LEVEL, boards)
        }
        return boards
    }

    private fun readBoardTree(
        node: JsonNode,
        parentCode: String?,
        level: Int,
        boards: MutableList<BoardDefinition>,
    ) {
        val board = readBoard(node, parentCode, level) ?: return
        boards.add(board)
        val children = node.path("children")
        if (!children.isArray) {
            return
        }
        for (child in children) {
            readBoardTree(child, board.code, level + 1, boards)
        }
    }

    private fun readBoard(node: JsonNode, parentCode: String?, level: Int): BoardDefinition? {
        val code = node.path("code").asString("").trim()
        val displayName = node.path("displayName").asString("").trim()
        if (code.isEmpty() || displayName.isEmpty()) {
            return null
        }
        val explicitParentCode = node.path("parentCode").asString("").trim()
        return BoardDefinition(
            code = code,
            parentCode = explicitParentCode.ifEmpty { parentCode },
            level = level,
            displayName = displayName,
            type = BoardType.INDUSTRY,
            labels = readLabels(node.path("labels")),
            aliases = readAliases(node.path("aliases")),
            sicRanges = readRanges(node.path("sicRanges")),
        )
    }

    private fun readLabels(node: JsonNode): Map<String, String> {
        if (!node.isObject) {
            return emptyMap()
        }
        val labels = LinkedHashMap<String, String>()
        node.properties().forEach { entry ->
            val value = entry.value.asString("").trim()
            if (entry.key.isNotBlank() && value.isNotBlank()) {
                labels[entry.key] = value
            }
        }
        return labels
    }

    private fun readAliases(node: JsonNode): List<Alias> {
        if (!node.isArray) {
            return emptyList()
        }
        val aliases = mutableListOf<Alias>()
        for (alias in node) {
            readAlias(alias)?.let { aliases.add(it) }
        }
        return aliases
    }

    private fun readAlias(node: JsonNode): Alias? {
        val provider = node.path("provider").asString("").trim()
        val code = node.path("code").asString("").trim()
        if (provider.isEmpty() || code.isEmpty()) {
            return null
        }
        return Alias(provider, code)
    }

    private fun readRanges(node: JsonNode): List<IntRange> {
        if (!node.isArray) {
            return emptyList()
        }
        val ranges = mutableListOf<IntRange>()
        for (range in node) {
            readRange(range.asString(""))?.let { ranges.add(it) }
        }
        return ranges
    }

    private fun readRange(value: String): IntRange? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            return null
        }
        val separator = trimmed.indexOf(RANGE_SEPARATOR)
        if (separator < 0) {
            val single = trimmed.toIntOrNull() ?: return null
            return single..single
        }
        val start = trimmed.substring(0, separator).trim().toIntOrNull() ?: return null
        val end = trimmed.substring(separator + 1).trim().toIntOrNull() ?: return null
        if (end < start) {
            return null
        }
        return start..end
    }

    private fun normalizedCode(code: String): String =
        code.trim().lowercase()

    private fun taxonomyVersion(root: JsonNode): String {
        val code = root.path("code").asString("").trim()
        val version = root.path("version").asString("").trim()
        require(code.isNotEmpty() && version.isNotEmpty()) {
            "Board taxonomy code and version must be defined."
        }
        return "$code:$version"
    }

    data class BoardDefinition(
        val code: String,
        val parentCode: String?,
        val level: Int,
        val displayName: String,
        val type: BoardType,
        val labels: Map<String, String>,
        val aliases: List<Alias>,
        val sicRanges: List<IntRange>,
    )

    data class Alias(
        val provider: String,
        val code: String,
    )

    private data class AliasKey(
        val provider: String,
        val code: String,
    )

    private data class Catalog(
        val version: String,
        val boards: List<BoardDefinition>,
        val byCode: Map<String, BoardDefinition>,
        val byDisplayName: Map<String, BoardDefinition>,
        val byAlias: Map<AliasKey, BoardDefinition>,
        val sicRanges: List<SicRange>,
    )

    private data class SicRange(
        val start: Int,
        val end: Int,
        val board: BoardDefinition,
    ) {
        fun contains(value: Int): Boolean =
            value in start..end

        fun size(): Int =
            end - start
    }

    companion object {
        const val CANONICAL_PROVIDER = "stoxio-sector"
        const val SWS_PROVIDER = "stoxio-sector-sws"
        const val SINA_PROVIDER = "stoxio-sector-sina"
        const val SEC_PROVIDER = "stoxio-sector-sec"
        const val FINNHUB_PROVIDER = "stoxio-sector-finnhub"
        const val CN_INDUSTRY_NAME_PROVIDER = "sina-board-name"
        const val FINNHUB_INDUSTRY_PROVIDER = "finnhub-industry"

        private const val RESOURCE_PATH = "market/board/global-sector-taxonomy.json"
        private const val RANGE_SEPARATOR = '-'
        private const val ROOT_LEVEL = 1
    }
}
