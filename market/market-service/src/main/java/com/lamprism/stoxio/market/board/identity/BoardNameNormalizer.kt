package com.lamprism.stoxio.market.board.identity

/**
 * Normalizes upstream board display names for conservative cross-source aliasing.
 *
 * @author RollW
 */
interface BoardNameNormalizer {

    fun normalize(name: String): String
}
