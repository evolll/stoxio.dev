package com.lamprism.stoxio.market.board.identity

import com.lamprism.stoxio.market.board.BoardId
import com.lamprism.stoxio.market.board.BoardType
import com.lamprism.stoxio.market.board.collect.RawBoardMembership
import com.lamprism.stoxio.market.board.persistence.BoardEntity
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
    private val boardNameNormalizer: BoardNameNormalizer,
) : BoardIdentityResolver {

    override fun resolve(sourceName: String, raw: RawBoardMembership): BoardEntity {
        val mapped = boardRepository.findBySourceMapping(sourceName, raw.sourceCode)
        if (mapped != null) {
            return mapped
        }

        val boardId = BoardId.of(raw.type, raw.name).canonical
        val exact = boardRepository.findByBoardId(boardId)
        if (exact != null) {
            return saveSourceCode(exact, sourceName, raw.sourceCode)
        }

        val compatible = compatibleNameMatch(raw)
        if (compatible != null) {
            return saveSourceCode(compatible, sourceName, raw.sourceCode)
        }

        val entity = BoardEntity().apply {
            id = boardId
            type = raw.type
            name = raw.name
            sourceCodes = mapOf(sourceName to raw.sourceCode)
        }
        return boardRepository.save(entity)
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
            .filter { board -> boardNameNormalizer.normalize(board.name) == normalizedName }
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

    private fun saveSourceCode(board: BoardEntity, sourceName: String, sourceCode: String): BoardEntity {
        // Source taxonomies are not identical. We only add upstream-code aliases to a board chosen by
        // conservative same-language matching; translations must be handled by explicit labels/aliases.
        val codes = board.sourceCodes.toMutableMap()
        if (codes[sourceName] == sourceCode) {
            return board
        }
        codes[sourceName] = sourceCode
        board.sourceCodes = codes
        return boardRepository.save(board)
    }
}
