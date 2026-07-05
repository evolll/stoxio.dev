package com.lamprism.stoxio.market.board.mapping

/**
 * Resolves a provider-specific board code for a stored board.
 *
 * @author RollW
 */
interface BoardProviderCodeLookup {

    fun findCode(boardId: String, provider: String): String?
}
