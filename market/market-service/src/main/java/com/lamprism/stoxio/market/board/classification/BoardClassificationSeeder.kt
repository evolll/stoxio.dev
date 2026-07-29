package com.lamprism.stoxio.market.board.classification

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.board.identity.BoardNameLookup
import com.lamprism.stoxio.market.board.persistence.BoardEntity
import com.lamprism.stoxio.market.board.persistence.BoardMappingEntity
import com.lamprism.stoxio.market.board.persistence.BoardMappingPayload
import com.lamprism.stoxio.market.board.persistence.BoardMappingRepository
import com.lamprism.stoxio.market.board.persistence.BoardRepository
import com.lamprism.stoxio.market.Region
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
        val seededBoards = LinkedHashMap<RegionalBoardKey, BoardEntity>()
        for (region in Region.entries) {
            for (definition in catalog.boards()) {
                val board = ensureBoard(definition, region)
                seededBoards[RegionalBoardKey(region, definition.code)] = board
                ensureRegionalMappings(board, definition, region)
            }
        }
        for (region in Region.entries) {
            for (definition in catalog.boards()) {
                val board = seededBoards[RegionalBoardKey(region, definition.code)] ?: continue
                val parentResourceId = definition.parentCode?.let { code ->
                    seededBoards[RegionalBoardKey(region, code)]?.resourceId
                }
                if (board.parentResourceId != parentResourceId) {
                    board.parentResourceId = parentResourceId
                    boardRepository.save(board)
                }
            }
        }
    }

    private fun ensureBoard(
        definition: BoardClassificationCatalog.BoardDefinition,
        region: Region,
    ): BoardEntity {
        val mapped = canonicalMapping(definition.code, region)
        val entity = mapped?.let { mapping -> boardRepository.findByBoardId(mapping.boardResourceId) }
            ?: BoardEntity().apply {
                resourceId = identifierGenerator.nextId()
            }
        entity.type = definition.type
        entity.displayName = definition.displayName
        entity.labels = definition.labels + mapOf(
            BoardEntity.REGION_LABEL to region.name,
            BoardEntity.TAXONOMY_CODE_LABEL to definition.code,
            BoardEntity.TAXONOMY_VERSION_LABEL to catalog.taxonomyVersion(),
        )
        return boardRepository.save(entity).also { board -> boardNameLookup.index(board) }
    }

    private fun canonicalMapping(code: String, region: Region): BoardMappingEntity? {
        val regional = boardMappingRepository.findByProviderAndCode(
            BoardClassificationCatalog.CANONICAL_PROVIDER,
            regionalCode(region, code),
        )
        if (regional != null || region != Region.GLOBAL) {
            return regional
        }
        return boardMappingRepository.findByProviderAndCode(
            BoardClassificationCatalog.CANONICAL_PROVIDER,
            code,
        )
    }

    private fun ensureRegionalMappings(
        board: BoardEntity,
        definition: BoardClassificationCatalog.BoardDefinition,
        region: Region,
    ) {
        ensureMapping(
            board.resourceId,
            BoardClassificationCatalog.CANONICAL_PROVIDER,
            regionalCode(region, definition.code),
        )
        if (region == Region.GLOBAL) {
            ensureMapping(board.resourceId, BoardClassificationCatalog.CANONICAL_PROVIDER, definition.code)
        }
        val regionalProviders = providersFor(region)
        for (provider in regionalProviders) {
            ensureMapping(board.resourceId, provider, definition.code)
        }
        for (alias in definition.aliases) {
            if (alias.provider in regionalProviders) {
                ensureMapping(board.resourceId, alias.provider, alias.code)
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

    private fun ensureMapping(boardResourceId: String, provider: String, code: String) {
        val mapping = boardMappingRepository.findByProviderAndCode(provider, code) ?: BoardMappingEntity()
        mapping.boardResourceId = boardResourceId
        mapping.provider = provider
        mapping.code = code
        mapping.payload = SEED_PAYLOAD
        boardMappingRepository.save(mapping)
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
}
