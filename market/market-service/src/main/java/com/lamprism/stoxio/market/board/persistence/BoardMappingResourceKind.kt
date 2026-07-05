package com.lamprism.stoxio.market.board.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * Resource kind for provider-to-board mappings.
 *
 * @author RollW
 */
object BoardMappingResourceKind : SystemResourceKind {
    override fun getName(): String = "BOARD_MAPPING"
    override fun getAliases(): List<String> = listOf()
}
