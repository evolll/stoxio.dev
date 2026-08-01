package com.lamprism.stoxio.market.board.persistence

import com.lamprism.stoxio.market.Region
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Guards regional board identity stored in the existing labels column.
 *
 * @author RollW
 */
class BoardEntityTest {

    @Test
    fun `reads region and taxonomy code from labels`() {
        val board = BoardEntity().apply {
            labels = mapOf(
                BoardEntity.REGION_LABEL to Region.US.name,
                BoardEntity.TAXONOMY_CODE_LABEL to "technology",
            )
        }

        assertEquals(Region.US, board.region())
        assertEquals("technology", board.taxonomyCode())
    }

    @Test
    fun `treats legacy board without region label as global`() {
        val board = BoardEntity()

        assertEquals(Region.GLOBAL, board.region())
        assertEquals("", board.taxonomyCode())
    }
}
