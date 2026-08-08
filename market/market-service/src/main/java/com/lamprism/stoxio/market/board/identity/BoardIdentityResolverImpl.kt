package com.lamprism.stoxio.market.board.identity

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.board.BoardType
import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog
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
    private val boardNameLookup: BoardNameLookup,
    private val identifierGenerator: IdentifierGenerator,
) : BoardIdentityResolver {

    override fun resolve(provider: String, raw: RawBoardMembership): BoardEntity {
        val existingMapping = boardMappingRepository.findByProviderAndCode(provider, raw.code)
        return boardFor(existingMapping)
            ?: associateCompatibleBoard(provider, raw, existingMapping)
            ?: createBoard(provider, raw, existingMapping)
    }

    override fun resolveExisting(provider: String, raw: RawBoardMembership): BoardEntity? {
        val existingMapping = boardMappingRepository.findByProviderAndCode(provider, raw.code)
        val mappedBoard = boardFor(existingMapping)
            ?.takeIf { board -> isCanonical(board) && hasCompatibleIdentity(raw, board) }
        return mappedBoard ?: associateCompatibleCanonicalBoard(provider, raw, existingMapping)
    }

    private fun boardFor(mapping: BoardMappingEntity?): BoardEntity? =
        mapping?.let { boardMapping -> boardRepository.findByBoardId(boardMapping.boardResourceId) }

    private fun associateCompatibleBoard(
        provider: String,
        raw: RawBoardMembership,
        existingMapping: BoardMappingEntity?,
    ): BoardEntity? {
        val compatible = compatibleNameMatch(raw) ?: return null
        associateProviderCode(compatible.resourceId, provider, raw.code, existingMapping)
        return compatible
    }

    private fun associateCompatibleCanonicalBoard(
        provider: String,
        raw: RawBoardMembership,
        existingMapping: BoardMappingEntity?,
    ): BoardEntity? {
        val compatible = compatibleCanonicalNameMatch(raw) ?: return null
        associateProviderCode(compatible.resourceId, provider, raw.code, existingMapping)
        return compatible
    }

    private fun createBoard(
        provider: String,
        raw: RawBoardMembership,
        existingMapping: BoardMappingEntity?
    ): BoardEntity {
        val entity = BoardEntity().apply {
            resourceId = identifierGenerator.nextId()
            type = raw.type
            displayName = raw.name
            labels = labelsOf(raw.name)
        }
        val saved = boardRepository.save(entity)
        boardNameLookup.index(saved)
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

    private fun compatibleCanonicalNameMatch(raw: RawBoardMembership): BoardEntity? {
        val exact = compatibleByType(raw, boardRepository.findByName(raw.name).filter(::isCanonical))
        if (exact != null) {
            return exact
        }
        val normalizedName = boardNameNormalizer.normalize(raw.name)
        if (normalizedName == raw.name.trim()) {
            return null
        }
        return compatibleByType(raw, boardNameLookup.find(normalizedName).filter(::isCanonical))
    }

    private fun isCanonical(board: BoardEntity): Boolean =
        boardMappingRepository.codesOf(board.resourceId, BoardClassificationCatalog.CANONICAL_PROVIDER).isNotEmpty()

    private fun hasCompatibleIdentity(raw: RawBoardMembership, board: BoardEntity): Boolean {
        if (compatibleByType(raw, listOf(board)) == null) {
            return false
        }
        return boardNameNormalizer.normalize(raw.name) == boardNameNormalizer.normalize(board.displayName)
    }

    private fun normalizedNameMatch(raw: RawBoardMembership): BoardEntity? {
        val normalizedName = boardNameNormalizer.normalize(raw.name)
        if (normalizedName == raw.name.trim()) {
            return null
        }
        return compatibleByType(raw, boardNameLookup.find(normalizedName))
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
