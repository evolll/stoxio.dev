package com.lamprism.stoxio.market.board.classification

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.identity.BoardNameLookup
import com.lamprism.stoxio.market.board.persistence.BoardEntity
import com.lamprism.stoxio.market.board.persistence.BoardMappingEntity
import com.lamprism.stoxio.market.board.persistence.BoardMappingPayload
import com.lamprism.stoxio.market.board.persistence.BoardMappingRepository
import com.lamprism.stoxio.market.board.persistence.BoardRepository
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Seeds reviewed cross-market classification boards and provider aliases.
 *
 * @author RollW
 */
@Component
class BoardClassificationSeeder(
    private val catalog: BoardClassificationCatalog,
    private val boardRepository: BoardRepository,
    private val boardMappingRepository: BoardMappingRepository,
    private val identifierGenerator: IdentifierGenerator,
    private val boardNameLookup: BoardNameLookup,
) {

    @EventListener(ApplicationReadyEvent::class)
    @Order(Ordered.HIGHEST_PRECEDENCE)
    @Transactional
    fun seed() {
        val definitions = catalog.boards()
        val state = loadState(definitions)
        val seededBoards = LinkedHashMap<RegionalBoardKey, BoardEntity>()
        for (region in Region.entries) {
            for (definition in definitions) {
                val board = ensureBoard(definition, region, state)
                seededBoards[RegionalBoardKey(region, definition.code)] = board
                ensureRegionalMappings(board, definition, region, state)
            }
        }
        for (region in Region.entries) {
            for (definition in definitions) {
                val board = seededBoards[RegionalBoardKey(region, definition.code)] ?: continue
                val parentResourceId = definition.parentCode?.let { code ->
                    seededBoards[RegionalBoardKey(region, code)]?.resourceId
                }
                if (board.parentResourceId != parentResourceId) {
                    board.parentResourceId = parentResourceId
                }
            }
        }
        val boards = seededBoards.values.distinctBy(BoardEntity::resourceId)
        boardRepository.saveAll(boards)
        boards.forEach(boardNameLookup::index)
        boardMappingRepository.saveAll(state.changedMappings.values)
    }

    private fun ensureBoard(
        definition: BoardClassificationCatalog.BoardDefinition,
        region: Region,
        state: SeedState,
    ): BoardEntity {
        val mapped = canonicalMapping(definition.code, region, state.mappings)
        val entity = mapped?.let { mapping -> state.boardsById[mapping.boardResourceId] }
            ?: BoardEntity().apply {
                resourceId = identifierGenerator.nextId()
            }
        entity.type = definition.type
        entity.displayName = definition.displayName
        entity.region = region
        entity.taxonomyCode = definition.code
        entity.labels = definition.labels + mapOf(BoardEntity.TAXONOMY_VERSION_LABEL to catalog.taxonomyVersion())
        state.boardsById[entity.resourceId] = entity
        return entity
    }

    private fun canonicalMapping(
        code: String,
        region: Region,
        mappings: Map<ProviderCodeKey, BoardMappingEntity>,
    ): BoardMappingEntity? {
        val regional = mappings[providerCodeKey(
            BoardClassificationCatalog.CANONICAL_PROVIDER,
            regionalCode(region, code),
        )]
        if (regional != null || region != Region.GLOBAL) {
            return regional
        }
        return mappings[providerCodeKey(BoardClassificationCatalog.CANONICAL_PROVIDER, code)]
    }

    private fun ensureRegionalMappings(
        board: BoardEntity,
        definition: BoardClassificationCatalog.BoardDefinition,
        region: Region,
        state: SeedState,
    ) {
        ensureMapping(
            board.resourceId,
            BoardClassificationCatalog.CANONICAL_PROVIDER,
            regionalCode(region, definition.code),
            state,
        )
        if (region == Region.GLOBAL) {
            ensureMapping(board.resourceId, BoardClassificationCatalog.CANONICAL_PROVIDER, definition.code, state)
        }
        val regionalProviders = providersFor(region)
        for (provider in regionalProviders) {
            ensureMapping(board.resourceId, provider, definition.code, state)
        }
        for (alias in definition.aliases) {
            if (alias.provider in regionalProviders) {
                ensureMapping(board.resourceId, alias.provider, alias.code, state)
            }
        }
    }

    private fun providersFor(region: Region): Set<String> =
        when (region) {
            Region.CN -> setOf(
                BoardClassificationCatalog.SWS_PROVIDER,
                BoardClassificationCatalog.SINA_PROVIDER,
                BoardClassificationCatalog.CN_INDUSTRY_NAME_PROVIDER,
                SWS_LEVEL_ONE_PROVIDER,
                SINA_BOARD_CODE_PROVIDER,
            )

            Region.US -> setOf(
                BoardClassificationCatalog.SEC_PROVIDER,
                BoardClassificationCatalog.FINNHUB_PROVIDER,
                BoardClassificationCatalog.FINNHUB_INDUSTRY_PROVIDER,
            )

            Region.HK, Region.GLOBAL -> emptySet()
        }

    private fun regionalCode(region: Region, code: String): String =
        "${region.name}:$code"

    // Board mapping columns use case-insensitive collation, so keys must match that semantics.
    private fun providerCodeKey(provider: String, code: String): ProviderCodeKey =
        ProviderCodeKey(provider.lowercase(), code.lowercase())

    private fun ensureMapping(
        boardResourceId: String,
        provider: String,
        code: String,
        state: SeedState,
    ) {
        val key = providerCodeKey(provider, code)
        val mapping = state.mappings.getOrPut(key) { BoardMappingEntity() }
        mapping.boardResourceId = boardResourceId
        mapping.provider = provider
        mapping.code = code
        mapping.payload = SEED_PAYLOAD
        state.changedMappings[key] = mapping
    }

    private fun loadState(
        definitions: List<BoardClassificationCatalog.BoardDefinition>,
    ): SeedState {
        val providers = LinkedHashSet<String>()
        val codes = LinkedHashSet<String>()
        providers.add(BoardClassificationCatalog.CANONICAL_PROVIDER)
        for (region in Region.entries) {
            val regionalProviders = providersFor(region)
            providers.addAll(regionalProviders)
            for (definition in definitions) {
                codes.add(regionalCode(region, definition.code))
                if (region == Region.GLOBAL) {
                    codes.add(definition.code)
                }
                for (alias in definition.aliases) {
                    if (alias.provider in regionalProviders) {
                        codes.add(alias.code)
                    }
                }
            }
        }
        val mappings = boardMappingRepository.findByProvidersAndCodes(providers, codes)
            .associateBy { mapping -> providerCodeKey(mapping.provider, mapping.code) }
            .toMutableMap()
        val boards = boardRepository.findByBoardIds(mappings.values.map { mapping -> mapping.boardResourceId })
            .associateBy(BoardEntity::resourceId)
            .toMutableMap()
        return SeedState(mappings, boards, LinkedHashMap())
    }

    companion object {
        private val SEED_PAYLOAD = BoardMappingPayload.CLASSIFICATION_SEED
        private const val SWS_LEVEL_ONE_PROVIDER = "sws-2021-level1"
        private const val SINA_BOARD_CODE_PROVIDER = "sina-board-code"
    }

    private data class RegionalBoardKey(
        val region: Region,
        val taxonomyCode: String,
    )

    private data class ProviderCodeKey(
        val provider: String,
        val code: String,
    )

    private data class SeedState(
        val mappings: MutableMap<ProviderCodeKey, BoardMappingEntity>,
        val boardsById: MutableMap<String, BoardEntity>,
        val changedMappings: MutableMap<ProviderCodeKey, BoardMappingEntity>,
    )
}
