package com.lamprism.stoxio.market.board.identity

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.board.BoardType
import com.lamprism.stoxio.market.board.collector.RawBoardMembership
import com.lamprism.stoxio.market.board.persistence.BoardEntity
import com.lamprism.stoxio.market.board.persistence.BoardMappingEntity
import com.lamprism.stoxio.market.board.persistence.BoardMappingRepository
import com.lamprism.stoxio.market.board.persistence.BoardRepository
import org.springframework.stereotype.Component

/**
 * Conservative board identity resolver across upstream taxonomies.
 *
 * @author RollW
 */
@Component
class BoardIdentityResolverImpl(
    private val boardRepository: BoardRepository,
    private val boardMappingRepository: BoardMappingRepository,
    private val boardNameNormalizer: BoardNameNormalizer,
    private val identifierGenerator: IdentifierGenerator,
) : BoardIdentityResolver {

    override fun resolve(provider: String, raw: RawBoardMembership): BoardEntity {
        val mapped = boardMappingRepository.findByProviderAndCode(provider, raw.code)
        if (mapped != null) {
            return boardRepository.findByBoardId(mapped.boardResourceId) ?: createBoard(provider, raw, mapped)
        }

        val compatible = compatibleNameMatch(raw)
        if (compatible != null) {
            associateProviderCode(compatible.resourceId, provider, raw.code, null)
            return compatible
        }

        return createBoard(provider, raw, null)
    }

    private fun createBoard(provider: String, raw: RawBoardMembership, existingMapping: BoardMappingEntity?): BoardEntity {
        val entity = BoardEntity().apply {
            resourceId = identifierGenerator.nextId()
            type = raw.type
            displayName = raw.name
            labels = labelsOf(raw.name)
        }
        val saved = boardRepository.save(entity)
        associateProviderCode(saved.resourceId, provider, raw.code, existingMapping)
        return saved
    }

    private fun compatibleNameMatch(raw: RawBoardMembership): BoardEntity? {
        val exact = compatibleByType(raw, boardRepository.findByName(raw.name))
        if (exact != null) {
            return exact
        }
        return normalizedNameMatch(raw)
    }

    private fun normalizedNameMatch(raw: RawBoardMembership): BoardEntity? {
        val normalizedName = boardNameNormalizer.normalize(raw.name)
        if (normalizedName == raw.name.trim()) {
            return null
        }
        val candidates = boardRepository.findAllBoards()
            .filter { board -> boardNameNormalizer.normalize(board.displayName) == normalizedName }
        return compatibleByType(raw, candidates)
    }

    private fun compatibleByType(raw: RawBoardMembership, candidates: List<BoardEntity>): BoardEntity? {
        if (candidates.isEmpty()) {
            return null
        }

        val sameTypeCandidates = candidates.filter { board -> board.type == raw.type }
        if (sameTypeCandidates.size == 1) {
            return sameTypeCandidates.first()
        }
        if (sameTypeCandidates.size > 1) {
            return null
        }

        if (raw.type != BoardType.GENERAL) {
            return null
        }

        val typedCandidates = candidates.filter { board -> board.type != BoardType.GENERAL }
        if (typedCandidates.size == 1) {
            return typedCandidates.first()
        }

        val generalCandidates = candidates.filter { board -> board.type == BoardType.GENERAL }
        if (generalCandidates.size == 1) {
            return generalCandidates.first()
        }
        return null
    }

    private fun associateProviderCode(
        boardResourceId: String,
        provider: String,
        code: String,
        existingMapping: BoardMappingEntity?,
    ) {
        val mapping = existingMapping ?: BoardMappingEntity()
        mapping.boardResourceId = boardResourceId
        mapping.provider = provider
        mapping.code = code
        boardMappingRepository.save(mapping)
    }

    private fun labelsOf(name: String): Map<String, String> =
        mapOf("zh-Hans" to name)
}
