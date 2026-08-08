package com.lamprism.stoxio.market.macro.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroIndicatorCatalog
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.policy.MacroRecentWindow
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Access to the macro_data table, including the latest-value lookup that backs the read API and
 * the upsert that keeps scheduled collection free of duplicate rows.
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
    fun latestByIndicator(region: MacroRegion, indicator: MacroIndicator): MacroDataEntity? {
        val rows = findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(MacroDataEntity_.indicator), indicator.code),
                    cb.equal(root.get(MacroDataEntity_.region), region),
                )
            },
            PageRequest.of(0, queryLimit(indicator, 1), Sort.by(Sort.Direction.DESC, MacroDataEntity_.DATA_DATE)),
        ).content
        return normalizedRows(region, indicator, rows).firstOrNull()
    }

    /**
     * Returns up to [limit] most recent data points for [indicator] in [region], oldest first.
     */
    fun historyByIndicator(region: MacroRegion, indicator: MacroIndicator, limit: Int): List<MacroDataEntity> {
        val safeLimit = limit.coerceAtMost(MacroRecentWindow.limitFor(indicator))
        val rows = findAll(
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
                queryLimit(indicator, safeLimit),
                Sort.by(Sort.Direction.DESC, MacroDataEntity_.DATA_DATE),
            ),
        ).content
        return normalizedRows(region, indicator, rows).take(safeLimit).reversed()
    }

    /**
     * Inserts a new observation or refreshes the existing observation for the same indicator,
     * region, and date. Refreshing is required when an upstream unit parser is corrected.
     */
    fun saveMacroData(entity: MacroDataEntity): MacroDataEntity? {
        val indicator = MacroIndicator.of(entity.indicator)
        entity.indicator = indicator.code
        val existing = findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(MacroDataEntity_.indicator), indicator.code),
                    cb.equal(root.get(MacroDataEntity_.region), entity.region),
                    cb.equal(root.get(MacroDataEntity_.dataDate), entity.dataDate),
                )
            },
            PageRequest.of(0, 1),
        ).content.firstOrNull()
        if (existing != null) {
            existing.value = entity.value
            existing.period = entity.period
            existing.updatedAt = Instant.now()
            return save(existing)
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
            .mapNotNull { entities ->
                val indicator = MacroIndicator.of(entities.first().indicator)
                normalizedRows(region, indicator, entities).firstOrNull()
            }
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

    private fun normalizedRows(
        region: MacroRegion,
        indicator: MacroIndicator,
        rows: List<MacroDataEntity>,
    ): List<MacroDataEntity> {
        if (indicator != MacroIndicatorCatalog.GDP) {
            if (indicator !in MONTHLY_COMPARABLE_INDICATORS) {
                return rows.sortedByDescending { entity -> entity.dataDate }
            }
            return validMonthlyRows(region, indicator, rows)
                .sortedWith(
                    compareByDescending<MacroDataEntity> { entity -> entity.updatedAt }
                        .thenByDescending { entity -> entity.dataDate },
                )
                .distinctBy { entity -> YearMonth.from(entity.dataDate) }
                .sortedByDescending { entity -> entity.dataDate }
        }
        return rows
            .filter { entity -> entity.dataDate.monthValue == 12 }
            .sortedByDescending { entity -> entity.dataDate }
            .distinctBy { entity -> entity.dataDate.year }
    }

    private fun validMonthlyRows(
        region: MacroRegion,
        indicator: MacroIndicator,
        rows: List<MacroDataEntity>,
    ): List<MacroDataEntity> {
        return rows.filter { entity ->
            when {
                region == MacroRegion.US && indicator in YEAR_OVER_YEAR_INDICATORS ->
                    entity.period == YearMonth.from(entity.dataDate).toString()

                indicator == MacroIndicatorCatalog.UNEMPLOYMENT ->
                    entity.period != entity.dataDate.year.toString()

                else -> true
            }
        }
    }

    private fun queryLimit(indicator: MacroIndicator, limit: Int): Int {
        return when {
            indicator == MacroIndicatorCatalog.GDP -> (limit + 1) * GDP_SOURCE_PERIODS_PER_YEAR
            indicator in MONTHLY_COMPARABLE_INDICATORS -> (limit + 1) * MONTHLY_SOURCE_PERIODS_PER_MONTH
            else -> limit
        }
    }

    private companion object {
        private const val MAX_LATEST_ROWS = 5_000
        private const val GDP_SOURCE_PERIODS_PER_YEAR = 4
        private const val MONTHLY_SOURCE_PERIODS_PER_MONTH = 2
        private val MONTHLY_COMPARABLE_INDICATORS = setOf(
            MacroIndicatorCatalog.CPI,
            MacroIndicatorCatalog.PPI,
            MacroIndicatorCatalog.RETAIL_SALES,
            MacroIndicatorCatalog.INDUSTRIAL_PRODUCTION,
            MacroIndicatorCatalog.UNEMPLOYMENT,
        )
        private val YEAR_OVER_YEAR_INDICATORS = setOf(
            MacroIndicatorCatalog.CPI,
            MacroIndicatorCatalog.PPI,
            MacroIndicatorCatalog.RETAIL_SALES,
            MacroIndicatorCatalog.INDUSTRIAL_PRODUCTION,
        )
    }
}
