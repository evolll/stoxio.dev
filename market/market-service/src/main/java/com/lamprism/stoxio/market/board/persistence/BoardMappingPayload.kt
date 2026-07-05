package com.lamprism.stoxio.market.board.persistence

/**
 * Structured metadata for a board provider mapping.
 *
 * @author RollW
 */
data class BoardMappingPayload(
    val kind: Kind? = null,
) {

    enum class Kind {
        CLASSIFICATION_SEED,
    }

    companion object {
        val EMPTY = BoardMappingPayload()
        val CLASSIFICATION_SEED = BoardMappingPayload(Kind.CLASSIFICATION_SEED)
    }
}
