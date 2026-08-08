package com.lamprism.stoxio.market.board.persistence

import com.lamprism.stoxio.market.board.identity.BoardNameLookup
import com.lamprism.stoxio.market.board.identity.BoardNameNormalizer
import java.util.concurrent.ConcurrentHashMap
import org.springframework.stereotype.Component

/**
 * Process-local normalized board-name index built from bounded database pages.
 *
 * @author RollW
 */
@Component
class BoardNameLookupImpl(
    private val boardRepository: BoardRepository,
    private val boardNameNormalizer: BoardNameNormalizer,
) : BoardNameLookup {

    private val boardById = ConcurrentHashMap<String, BoardEntity>()
    private val idsByNormalizedName = ConcurrentHashMap<String, MutableSet<String>>()
    private val normalizedNameById = ConcurrentHashMap<String, String>()
    private val monitor = Any()

    @Volatile
    private var initialized = false

    override fun find(normalizedName: String): List<BoardEntity> {
        ensureInitialized()
        return idsByNormalizedName[normalizedName]
            ?.mapNotNull { id -> boardById[id] }
            ?: emptyList()
    }

    override fun index(board: BoardEntity) {
        synchronized(monitor) {
            val normalizedName = boardNameNormalizer.normalize(board.displayName)
            normalizedNameById.put(board.resourceId, normalizedName)?.let { previousName ->
                idsByNormalizedName[previousName]?.remove(board.resourceId)
            }
            boardById[board.resourceId] = board
            idsByNormalizedName.computeIfAbsent(normalizedName) { ConcurrentHashMap.newKeySet<String>() }
                .add(board.resourceId)
        }
    }

    private fun ensureInitialized() {
        if (initialized) {
            return
        }
        synchronized(monitor) {
            if (initialized) {
                return
            }
            var afterResourceId: String? = null
            while (true) {
                val boards = boardRepository.findAllBoardsAfter(afterResourceId, BATCH_SIZE)
                for (board in boards) {
                    index(board)
                }
                if (boards.size < BATCH_SIZE) {
                    initialized = true
                    return
                }
                afterResourceId = boards.last().resourceId
            }
        }
    }

    companion object {
        private const val BATCH_SIZE = 100
    }
}
