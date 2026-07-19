package com.lamprism.stoxio.market.macro.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.policy.MacroRecentWindow
import java.time.LocalDate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Access to the macro_data table, including the latest-value lookup that backs the read API and
 * the idempotent insert that keeps scheduled collection free of duplicate rows.
 *
 * Every lookup is scoped by (indicator, region) because the same conceptual indicator is stored for
 * more than one region.
 *
 * @author RollW
 */
@Component
class MacroDataRepository(
    macroDataDao: MacroDataDao,
) : CommonRepository<MacroDataEntity, Long>(macroDataDao) {

    /**
     * Returns the most recent data point for [indicator] in [region] by data date, or null if none
     * is stored.
     */
    fun latestByIndicator(region: MacroRegion, indicator: MacroIndicator): MacroDataEntity? =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(MacroDataEntity_.indicator), indicator.code),
                    cb.equal(root.get(MacroDataEntity_.region), region),
                )
            },
            PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, MacroDataEntity_.DATA_DATE)),
        ).content.firstOrNull()

    /**
     * Returns up to [limit] most recent data points for [indicator] in [region], oldest first.
     */
    fun historyByIndicator(region: MacroRegion, indicator: MacroIndicator, limit: Int): List<MacroDataEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(MacroDataEntity_.indicator), indicator.code),
                    cb.equal(root.get(MacroDataEntity_.region), region),
                    cb.greaterThanOrEqualTo(
                        root.get(MacroDataEntity_.dataDate),
                        MacroRecentWindow.earliestDate(indicator),
                    ),
                )
            },
            PageRequest.of(
                0,
                limit.coerceAtMost(MacroRecentWindow.limitFor(indicator)),
                Sort.by(Sort.Direction.DESC, MacroDataEntity_.DATA_DATE),
            ),
        ).content.reversed()

    /**
     * Whether a value for [indicator] in [region] on [date] is already stored, used to guard against
     * duplicate inserts.
     */
    fun existsByIndicatorAndDate(region: MacroRegion, indicator: MacroIndicator, date: LocalDate): Boolean =
        count { root, _, cb ->
            cb.and(
                cb.equal(root.get(MacroDataEntity_.indicator), indicator.code),
                cb.equal(root.get(MacroDataEntity_.region), region),
                cb.equal(root.get(MacroDataEntity_.dataDate), date),
            )
        } > 0

    /**
     * Saves [entity] only when no value for the same indicator, region and data date exists, so
     * re-running collection on the same day never produces duplicate rows.
     */
    fun saveMacroData(entity: MacroDataEntity): MacroDataEntity? {
        val indicator = MacroIndicator.of(entity.indicator)
        entity.indicator = indicator.code
        if (existsByIndicatorAndDate(entity.region, indicator, entity.dataDate)) {
            return null
        }
        return save(entity)
    }

    /**
     * Returns the latest row for each indicator stored in [region].
     */
    fun latestByRegion(region: MacroRegion): List<MacroDataEntity> {
        val rows = findAll(
            { root, _, cb -> cb.equal(root.get(MacroDataEntity_.region), region) },
            PageRequest.of(0, MAX_LATEST_ROWS, Sort.by(Sort.Direction.DESC, MacroDataEntity_.DATA_DATE)),
        ).content
        return rows
            .groupBy { entity -> MacroIndicator.of(entity.indicator).code }
            .values
            .mapNotNull { entities -> entities.maxByOrNull { entity -> entity.dataDate } }
            .sortedBy { entity -> MacroIndicator.of(entity.indicator).code }
    }

    /**
     * Returns the total number of stored macro data rows.
     */
    fun findAllPaged(pageRequest: PageRequest): org.springframework.data.domain.Page<MacroDataEntity> =
        findAll(
            PageRequest.of(
                pageRequest.pageNumber,
                pageRequest.pageSize,
                Sort.by(Sort.Direction.DESC, MacroDataEntity_.DATA_DATE)
            )
        )

    fun countAll(): Long = count()

    /**
     * Returns the most recent data date across all indicators, or null if nothing is stored.
     */
    fun latestTimestamp(): LocalDate? {
        val result = findAll(
            { root, query, cb ->
                query.orderBy(cb.desc(root.get(MacroDataEntity_.dataDate)))
                cb.conjunction()
            },
            PageRequest.of(0, 1),
        ).content.firstOrNull()
        return result?.dataDate
    }

    private companion object {
        private const val MAX_LATEST_ROWS = 5_000
    }
}
