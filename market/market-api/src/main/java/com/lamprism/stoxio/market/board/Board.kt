package com.lamprism.stoxio.market.board

/**
 * A classification board (industry or concept) an instrument can belong to.
 *
 * [id] is the self-owned canonical id ("BOARD_TYPE.slug"); [sourceCodes] maps a data-source name to
 * that source's own board code (for example {"eastmoney": "BK0999"}), kept internal so adding a new
 * source is just another map entry and the external id never changes.
 *
 * @param id the canonical self-owned board id
 * @param type the board kind
 * @param name the display name
 * @param sourceCodes per-source upstream board codes, keyed by source name
 *
 * @author RollW
 */
data class Board(
    val id: String,
    val type: BoardType,
    val name: String,
    val sourceCodes: Map<String, String> = emptyMap(),
)
