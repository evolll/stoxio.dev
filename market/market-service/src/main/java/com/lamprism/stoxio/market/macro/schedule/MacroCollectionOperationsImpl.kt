package com.lamprism.stoxio.market.macro.schedule

import com.lamprism.stoxio.market.collection.MarketCollectionOperations
import com.lamprism.stoxio.market.macro.persistence.MacroDataRepository
import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * Macro collection freshness and maintenance operations.
 *
 * @author RollW
 */
@Component
class MacroCollectionOperationsImpl(
    private val macroDataRepository: MacroDataRepository,
    private val macroCollectScheduler: MacroCollectScheduler,
) : MarketCollectionOperations.Macro {

    override fun latestTimestamp(): LocalDate? {
        return macroDataRepository.latestTimestamp()
    }

    override fun collect() {
        macroCollectScheduler.collect()
    }
}
