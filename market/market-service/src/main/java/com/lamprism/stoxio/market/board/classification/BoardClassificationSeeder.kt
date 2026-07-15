package com.lamprism.stoxio.market.board.classification

import com.lamprism.stoxio.common.id.IdentifierGenerator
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
        val seededBoards = LinkedHashMap<String, BoardEntity>()
        for (definition in catalog.boards()) {
            val board = ensureBoard(definition)
            seededBoards[definition.code] = board
            ensureMapping(board.resourceId, BoardClassificationCatalog.CANONICAL_PROVIDER, definition.code)
            ensureMapping(board.resourceId, BoardClassificationCatalog.SWS_PROVIDER, definition.code)
            ensureMapping(board.resourceId, BoardClassificationCatalog.SINA_PROVIDER, definition.code)
            ensureMapping(board.resourceId, BoardClassificationCatalog.SEC_PROVIDER, definition.code)
            ensureMapping(board.resourceId, BoardClassificationCatalog.FINNHUB_PROVIDER, definition.code)
            for (alias in definition.aliases) {
                ensureMapping(board.resourceId, alias.provider, alias.code)
            }
        }
        for (definition in catalog.boards()) {
            val board = seededBoards[definition.code] ?: continue
            val parentResourceId = definition.parentCode?.let { code -> seededBoards[code]?.resourceId }
            if (board.parentResourceId != parentResourceId) {
                board.parentResourceId = parentResourceId
                boardRepository.save(board)
            }
        }
    }

    private fun ensureBoard(definition: BoardClassificationCatalog.BoardDefinition): BoardEntity {
        val mapped = boardMappingRepository.findByProviderAndCode(
            BoardClassificationCatalog.CANONICAL_PROVIDER,
            definition.code,
        )
        val entity = mapped?.let { mapping -> boardRepository.findByBoardId(mapping.boardResourceId) }
            ?: BoardEntity().apply {
                resourceId = identifierGenerator.nextId()
            }
        entity.type = definition.type
        entity.displayName = definition.displayName
        entity.labels = definition.labels
        return boardRepository.save(entity).also { board -> boardNameLookup.index(board) }
    }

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
    }
}
