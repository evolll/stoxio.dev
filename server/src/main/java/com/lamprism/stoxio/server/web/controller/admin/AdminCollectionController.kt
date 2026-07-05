package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.board.BoardQuery
import com.lamprism.stoxio.market.instrument.InstrumentWatchlist
import com.lamprism.stoxio.server.service.SystemOperationsFacade
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.CollectionStatusView
import com.lamprism.stoxio.server.web.controller.market.model.BoardView
import com.lamprism.stoxio.server.web.controller.market.model.InstrumentView
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping

/**
 * Admin endpoints for market data collection: a freshness view and a manual trigger.
 *
 * @author RollW
 */
@AdminApi
class AdminCollectionController(
    private val systemOperations: SystemOperationsFacade,
    private val instrumentWatchlist: InstrumentWatchlist,
    private val boardQuery: BoardQuery,
) {

    /**
     * Returns how fresh the stored quote, news and macro data is.
     */
    @GetMapping("/collection/status")
    fun status(): HttpResponse<CollectionStatusView> {
        val status = systemOperations.collectionStatus()
        return HttpResponse.success(
            CollectionStatusView(
                lastQuoteTime = status.lastQuoteTime,
                lastNewsTime = status.lastNewsTime,
                lastMacroTime = status.lastMacroTime,
            )
        )
    }

    /**
     * Runs the quote, news and macro collectors once.
     */
    @PostMapping("/collection/trigger")
    fun trigger(): HttpResponse<Unit> {
        systemOperations.triggerCollection()
        return HttpResponse.success(null)
    }

    /**
     * Returns instruments explicitly watched by the collection scheduler.
     */
    @GetMapping("/collection/instruments")
    fun instruments(): HttpResponse<List<InstrumentView>> =
        HttpResponse.success(instrumentWatchlist.listAll().map { InstrumentView.from(it) })

    /**
     * Marks an instrument as collected by the scheduler.
     */
    @PutMapping("/collection/instruments/{instrumentId}")
    fun watchInstrument(@PathVariable instrumentId: String): HttpResponse<Unit> {
        val id = InstrumentId.parse(instrumentId)
        instrumentWatchlist.markWatched(id, id.code)
        return HttpResponse.success(null)
    }

    /**
     * Refreshes board memberships for one instrument from all configured board sources.
     */
    @PutMapping("/collection/instruments/{instrumentId}/boards")
    fun refreshInstrumentBoards(@PathVariable instrumentId: String): HttpResponse<List<BoardView>> {
        val id = InstrumentId.parse(instrumentId)
        return HttpResponse.success(boardQuery.refreshBoards(id).map { BoardView.from(it) })
    }

    /**
     * Removes an instrument from scheduled collection while preserving catalog metadata.
     */
    @DeleteMapping("/collection/instruments/{instrumentId}")
    fun unwatchInstrument(@PathVariable instrumentId: String): HttpResponse<Unit> {
        instrumentWatchlist.remove(InstrumentId.parse(instrumentId))
        return HttpResponse.success(null)
    }
}
