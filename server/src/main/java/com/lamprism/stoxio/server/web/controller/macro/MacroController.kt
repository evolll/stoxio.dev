package com.lamprism.stoxio.server.web.controller.macro

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroQuery
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.macro.model.MacroDataPointView
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestParam
import tech.rollw.common.web.CommonErrorCode

/**
 * Macroeconomic data endpoints backed by the persisted read API. Restricted to authenticated
 * users. Every endpoint is scoped by an explicit region (CN, US, ...) since the same indicator is
 * served for more than one region.
 *
 * @author RollW
 */
@Api
class MacroController(
    private val macroQuery: MacroQuery,
) {

    /**
     * Returns the latest stored value for the given macro indicator in [region], or a not-found
     * envelope when none is stored.
     */
    @GetMapping("/macro/{region}/indicator/{indicator}")
    fun latest(
        @PathVariable region: String,
        @PathVariable indicator: String,
    ): HttpResponse<MacroDataPointView> {
        val point = macroQuery.latestValue(parseRegion(region), parseIndicator(indicator))
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(MacroDataPointView.from(point))
    }

    /**
     * Returns up to [limit] most recent stored values for the given macro indicator in [region],
     * oldest first.
     */
    @GetMapping("/macro/{region}/indicator/{indicator}/history")
    fun history(
        @PathVariable region: String,
        @PathVariable indicator: String,
        @RequestParam(defaultValue = "10") limit: Int,
    ): HttpResponse<List<MacroDataPointView>> {
        return HttpResponse.success(
            macroQuery.history(parseRegion(region), parseIndicator(indicator), limit)
                .map { MacroDataPointView.from(it) },
        )
    }

    /**
     * Returns the latest stored value for every macro indicator that has data in [region].
     */
    @GetMapping("/macro/{region}/latest")
    fun allLatest(@PathVariable region: String): HttpResponse<List<MacroDataPointView>> =
        HttpResponse.success(macroQuery.allLatest(parseRegion(region)).map { MacroDataPointView.from(it) })

    private fun parseIndicator(raw: String): MacroIndicator =
        try {
            MacroIndicator.valueOf(raw.uppercase())
        } catch (cause: IllegalArgumentException) {
            throw StoxioException(CommonErrorCode.ERROR_ILLEGAL_ARGUMENT, cause)
        }

    private fun parseRegion(raw: String): MacroRegion =
        try {
            MacroRegion.valueOf(raw.uppercase())
        } catch (cause: IllegalArgumentException) {
            throw StoxioException(CommonErrorCode.ERROR_ILLEGAL_ARGUMENT, cause)
        }
}
