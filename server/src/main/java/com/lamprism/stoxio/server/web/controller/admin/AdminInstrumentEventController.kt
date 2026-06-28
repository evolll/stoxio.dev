package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.InstrumentEventProvider
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.portfolio.model.InstrumentEventView
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable

/**
 * Admin endpoints for instrument-level portfolio events.
 *
 * @author RollW
 */
@AdminApi
class AdminInstrumentEventController(
    private val instrumentEventProvider: InstrumentEventProvider,
) {

    @GetMapping("/portfolio/instruments/{instrumentId}/events")
    fun instrumentEvents(
        @PathVariable instrumentId: String,
    ): HttpResponse<List<InstrumentEventView>> {
        val events = instrumentEventProvider.list(InstrumentId.parse(instrumentId))
        return HttpResponse.success(events.map { InstrumentEventView.from(it) })
    }
}
