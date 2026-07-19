package com.lamprism.stoxio.market.macro.query

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.market.browse.CollectedMacroData
import com.lamprism.stoxio.market.browse.CollectedMarketDataBrowser
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.persistence.MacroDataRepository
import org.springframework.stereotype.Component
import org.springframework.data.domain.PageRequest as SpringPageRequest

/**
 * Browses stored macro data points for the admin data console.
 *
 * @author RollW
 */
@Component
class CollectedMacroDataBrowserImpl(
    private val macroDataRepository: MacroDataRepository,
) : CollectedMarketDataBrowser.Macro {

    override fun browse(pageRequest: PageRequest): Page<CollectedMacroData> {
        val page = macroDataRepository.findAllPaged(
            SpringPageRequest.of(pageRequest.page, pageRequest.size),
        )
        return Page(
            content = page.content.map { entity ->
                CollectedMacroData(
                    indicator = MacroIndicator.of(entity.indicator),
                    region = entity.region,
                    value = entity.value,
                    dataDate = entity.dataDate,
                )
            },
            page = page.number,
            size = page.size,
            total = page.totalElements,
        )
    }
}
