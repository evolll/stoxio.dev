package com.lamprism.stoxio.market.board

import com.lamprism.stoxio.market.Region

/**
 * A classification board (industry or concept) an instrument can belong to.
 *
 * [id] is the self-owned board resource id. Provider-specific board codes are internal mappings and
 * are not exposed on the board model.
 *
 * @param id the self-owned board id
 * @param type the board kind
 * @param name the display name
 * @param parentId the parent board id in the canonical hierarchy, or null for a root board
 *
 * @author RollW
 */
data class Board(
    val id: String,
    val type: BoardType,
    val name: String,
    val region: Region,
    val taxonomyCode: String,
    val parentId: String? = null,
)
