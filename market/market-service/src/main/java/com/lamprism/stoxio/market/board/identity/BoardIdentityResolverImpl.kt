package com.lamprism.stoxio.market.board.identity

import com.lamprism.stoxio.market.board.BoardId
import com.lamprism.stoxio.market.board.BoardType
import com.lamprism.stoxio.market.board.collect.RawBoardMembership
import com.lamprism.stoxio.market.persistence.BoardEntity
import com.lamprism.stoxio.market.persistence.BoardRepository
import org.springframework.stereotype.Component

/**
 * Conservative board identity resolver across upstream taxonomies.
 *
 * @author RollW
 */
@Component
class BoardIdentityResolverImpl(
    private val boardRepository: BoardRepository,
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
        val candidates = boardRepository.findByName(raw.name)
        if (candidates.isEmpty()) {
            return null
        }
        candidates.firstOrNull { board -> board.type == raw.type }?.let { return it }
        if (raw.type == BoardType.GENERAL) {
            val typedCandidates = candidates.filter { board -> board.type != BoardType.GENERAL }
            if (typedCandidates.size == 1) {
                return typedCandidates.first()
            }
        }
        return null
    }

    private fun saveSourceCode(board: BoardEntity, sourceName: String, sourceCode: String): BoardEntity {
        // Source taxonomies are not identical. We only add exact upstream-code aliases to an existing
        // board chosen by conservative matching; no fuzzy name matching is performed here.
        val codes = board.sourceCodes.toMutableMap()
        if (codes[sourceName] == sourceCode) {
            return board
        }
        codes[sourceName] = sourceCode
        board.sourceCodes = codes
        return boardRepository.save(board)
    }
}
