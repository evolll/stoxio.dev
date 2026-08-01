package com.lamprism.stoxio.market.board.classification

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import tools.jackson.databind.ObjectMapper

/**
 * Guards the reviewed cross-market taxonomy contract.
 *
 * @author RollW
 */
class BoardClassificationCatalogTest {

    private val catalog = BoardClassificationCatalog(ObjectMapper())

    @Test
    fun `loads versioned taxonomy and provider aliases`() {
        assertEquals("stoxio-industry:1", catalog.taxonomyVersion())
        assertEquals(
            "energy.coal",
            catalog.boardByAlias("sws-2021-level1", "801950")?.code,
        )
        assertEquals(
            "information-technology",
            catalog.boardByAlias("finnhub-industry", "Technology")?.code,
        )
    }

    @Test
    fun `maps sic to the most specific reviewed board`() {
        val board = assertNotNull(catalog.boardBySic("3571"))

        assertEquals("information-technology.hardware", board.code)
        assertEquals(
            listOf(
                "information-technology",
                "information-technology.computing",
                "information-technology.hardware",
            ),
            catalog.lineageOf(board).map { item -> item.code },
        )
    }
}
