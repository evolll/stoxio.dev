package com.lamprism.stoxio.recommendation.refresh

import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.job.JobDefinition
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobRunner
import com.lamprism.stoxio.job.JobScheduleContributor
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.calendar.TradingCalendar
import com.lamprism.stoxio.market.performance.PerformanceAnalysisInput
import com.lamprism.stoxio.market.performance.PerformanceAnalytics
import com.lamprism.stoxio.market.performance.PerformanceObservation
import com.lamprism.stoxio.market.performance.RiskFreeRateProvider
import com.lamprism.stoxio.market.performance.RiskFreeRateSeries
import com.lamprism.stoxio.market.performance.RiskFreeRateTenor
import com.lamprism.stoxio.market.performance.TotalReturnSeries
import com.lamprism.stoxio.market.performance.TotalReturnSeriesProvisioner
import com.lamprism.stoxio.market.performance.TotalReturnSeriesStatus
import com.lamprism.stoxio.recommendation.AnalysisHorizon
import com.lamprism.stoxio.recommendation.RecommendationCandidateSnapshot
import com.lamprism.stoxio.recommendation.RecommendationEditionSnapshotPayload
import com.lamprism.stoxio.recommendation.RecommendationEligibility
import com.lamprism.stoxio.recommendation.RecommendationStatePayload
import com.lamprism.stoxio.recommendation.capacity.RecommendationCapacityGuard
import com.lamprism.stoxio.recommendation.capacity.RecommendationCapacityStatus
import com.lamprism.stoxio.recommendation.pool.RecommendationPoolBuilder
import com.lamprism.stoxio.recommendation.pool.RecommendationPoolCandidate
import com.lamprism.stoxio.recommendation.publication.RecommendationGenerationSequence
import com.lamprism.stoxio.recommendation.publication.RecommendationPublicationRequest
import com.lamprism.stoxio.recommendation.publication.RecommendationPublicationStatus
import com.lamprism.stoxio.recommendation.publication.RecommendationPublisher
import com.lamprism.stoxio.recommendation.scoring.RecommendationModelPolicy
import com.lamprism.stoxio.recommendation.scoring.RecommendationScorer
import com.lamprism.stoxio.recommendation.scoring.RecommendationScoringCandidate
import com.lamprism.stoxio.recommendation.scoring.RecommendationScoringResult
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Runs bounded recall, persisted total-return provisioning, scoring, and atomic publication.
 *
 * @author RollW
 */
@Service
class RecommendationRefreshJob(
    private val poolBuilder: RecommendationPoolBuilder,
    private val totalReturnSeriesProvisioner: TotalReturnSeriesProvisioner,
    private val performanceAnalytics: PerformanceAnalytics,
    private val riskFreeRateProvider: RiskFreeRateProvider,
    private val recommendationScorer: RecommendationScorer,
    private val generationSequence: RecommendationGenerationSequence,
    private val recommendationPublisher: RecommendationPublisher,
    private val capacityGuard: RecommendationCapacityGuard,
    private val tradingCalendar: TradingCalendar,
    private val clock: Clock,
) : JobRunner, JobScheduleContributor {

    private val logger = LoggerFactory.getLogger(RecommendationRefreshJob::class.java)

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Recommendation Refresh",
        description = "Builds and atomically publishes versioned recommendation rankings.",
    )

    override fun schedules(): List<JobScheduleDefinition> {
        return listOf(
            JobScheduleDefinition(
                definitionKey = DEFAULT_SCHEDULE_KEY,
                jobKey = JOB_KEY,
                trigger = JobTrigger(
                    type = JobTriggerType.CRON,
                    cron = DEFAULT_CRON,
                    zone = DEFAULT_ZONE,
                ),
                metadata = JobScheduleMetadata(
                    title = "Recommendation refresh",
                    description = "Daily post-close recommendation ranking refresh.",
                ),
            ),
        )
    }

    override fun run(context: JobContext): JobResult {
        val capacity = capacityGuard.snapshot()
        if (capacity.status >= RecommendationCapacityStatus.PROTECTION) {
            return JobResult(
                summary = "Recommendation refresh skipped by storage protection.",
                metrics = mapOf(
                    "capacityStatus" to capacity.status.name,
                    "databaseBytes" to capacity.databaseBytes,
                    "availableDiskBytes" to capacity.availableDiskBytes,
                    "diskProbeStatus" to capacity.diskProbeStatus.name,
                ),
            )
        }
        val dataDate = tradingCalendar.lastTradingDay(Region.CN, LocalDate.now(clock.withZone(CN_ZONE)))
        val benchmarkSeries = runCatching { loadBenchmarkSeries(dataDate) }.getOrElse { cause ->
            logger.error(
                "Recommendation benchmark provisioning failed: {}",
                cause.message ?: cause.javaClass.simpleName,
            )
            return JobResult(
                summary = "Recommendation refresh skipped because the benchmark is unavailable.",
                metrics = mapOf(
                    "publishedTypeCount" to 0,
                    "failedTypeCount" to REFRESH_TYPES.size,
                    "databaseBytes" to capacity.databaseBytes,
                    "availableDiskBytes" to capacity.availableDiskBytes,
                    "diskProbeStatus" to capacity.diskProbeStatus.name,
                ),
                output = mapOf(
                    "dataDate" to dataDate.toString(),
                    "benchmarkFailure" to (cause.message ?: cause::class.java.simpleName),
                ),
            )
        }
        val results = mutableListOf<TypeRefreshResult>()
        val failures = linkedMapOf<String, String>()
        for (instrumentType in REFRESH_TYPES) {
            runCatching { refresh(instrumentType, dataDate, benchmarkSeries) }
                .onSuccess(results::add)
                .onFailure { cause ->
                    failures[instrumentType.name] = cause.message ?: cause::class.java.simpleName
                    logger.error(
                        "Recommendation refresh failed for {}: {}",
                        instrumentType,
                        cause.message ?: cause.javaClass.simpleName,
                    )
                }
        }
        return JobResult(
            summary = "Recommendation refresh completed for ${results.size} of ${REFRESH_TYPES.size} types.",
            metrics = mapOf(
                "publishedTypeCount" to results.count { result ->
                    result.publicationStatus == RecommendationPublicationStatus.PUBLISHED
                },
                "completedTypeCount" to results.size,
                "failedTypeCount" to failures.size,
                "candidateCount" to results.sumOf(TypeRefreshResult::candidateCount),
                "databaseBytes" to capacity.databaseBytes,
                "availableDiskBytes" to capacity.availableDiskBytes,
                "diskProbeStatus" to capacity.diskProbeStatus.name,
            ),
            output = mapOf(
                "dataDate" to dataDate.toString(),
                "failures" to failures,
                "publicationStatuses" to results.associate { result ->
                    result.instrumentType.name to result.publicationStatus.name
                },
            ),
        )
    }

    private fun refresh(
        instrumentType: InstrumentType,
        dataDate: LocalDate,
        benchmarkSeries: TotalReturnSeries,
    ): TypeRefreshResult {
        val generation = generationSequence.next()
        val pool = poolBuilder.build(instrumentType)
        check(pool.isNotEmpty()) {
            "Recommendation pool is empty for $instrumentType."
        }
        val candidatesById = pool.associateBy { candidate -> candidate.instrumentId.canonical }
        val scoringInputs = AnalysisHorizon.entries.associateWith {
            ArrayList<RecommendationScoringCandidate>(pool.size)
        }
        val riskFreeRates = riskFreeRates(benchmarkSeries)
        val startDate = dataDate.minusYears(LONGEST_WINDOW_YEARS)
        for (batch in pool.chunked(PROVISION_BATCH_SIZE)) {
            check(capacityGuard.snapshot().status < RecommendationCapacityStatus.PROTECTION) {
                "Recommendation candle expansion stopped by storage protection."
            }
            val series = totalReturnSeriesProvisioner.provision(
                batch.map(RecommendationPoolCandidate::instrumentId),
                startDate,
                dataDate,
            )
            appendScoringInputs(series, benchmarkSeries, riskFreeRates, candidatesById, scoringInputs)
        }
        val scoringResults = AnalysisHorizon.entries.map { horizon ->
            recommendationScorer.score(horizon, scoringInputs.getValue(horizon))
        }
        verifyCoverage(instrumentType, pool.size, scoringResults)
        val stateCandidates = scoringResults.flatMap(RecommendationScoringResult::candidates)
        val editionCandidates = scoringResults.flatMap { result ->
            selectPublishedCandidates(instrumentType, result.candidates)
        }
        val model = scoringResults.first().model
        val publication = recommendationPublisher.publish(
            RecommendationPublicationRequest(
                instrumentType = instrumentType,
                generation = generation,
                dataDate = dataDate,
                modelVersion = model.modelVersion,
                statePayload = RecommendationStatePayload(candidates = stateCandidates),
                editionSnapshot = RecommendationEditionSnapshotPayload(
                    model = model,
                    candidates = editionCandidates,
                ),
            ),
        )
        return TypeRefreshResult(instrumentType, pool.size, publication.status)
    }

    private fun loadBenchmarkSeries(dataDate: LocalDate): TotalReturnSeries {
        val series = totalReturnSeriesProvisioner.provision(
            listOf(BENCHMARK_INSTRUMENT_ID),
            dataDate.minusYears(LONGEST_WINDOW_YEARS),
            dataDate,
        ).single()
        check(series.status == TotalReturnSeriesStatus.AVAILABLE) {
            "Recommendation benchmark return series is unavailable: ${series.status}."
        }
        return series
    }

    private fun appendScoringInputs(
        series: List<TotalReturnSeries>,
        benchmarkSeries: TotalReturnSeries,
        riskFreeRates: Map<AnalysisHorizon, RiskFreeRateSeries>,
        candidatesById: Map<String, RecommendationPoolCandidate>,
        scoringInputs: Map<AnalysisHorizon, MutableList<RecommendationScoringCandidate>>,
    ) {
        for (returnSeries in series) {
            val candidate = candidatesById.getValue(returnSeries.instrumentId.canonical)
            for (horizon in AnalysisHorizon.entries) {
                val observations = returnSeries.observations.takeLast(
                    RecommendationModelPolicy.targetObservations(horizon),
                )
                val riskFreeRate = riskFreeRates.getValue(horizon)
                val performance = performanceAnalytics.analyze(
                    PerformanceAnalysisInput(
                        returns = observations,
                        benchmarkReturns = benchmarkSeries.observations.takeLast(
                            RecommendationModelPolicy.targetObservations(horizon),
                        ),
                        riskFreeReturns = riskFreeRate.observations,
                        riskFreeRateStatus = riskFreeRate.status,
                    ),
                )
                scoringInputs.getValue(horizon).add(
                    RecommendationScoringCandidate(
                        instrumentId = returnSeries.instrumentId,
                        instrumentName = candidate.instrumentName,
                        category = candidate.category,
                        performance = performance,
                        recallReasons = candidate.recallReasons,
                        adjustmentBasis = returnSeries.adjustmentBasis,
                        seriesStatus = returnSeries.status,
                        benchmarkInstrumentId = benchmarkSeries.instrumentId,
                        benchmarkSeriesStatus = benchmarkSeries.status,
                    ),
                )
            }
        }
    }

    private fun riskFreeRates(benchmarkSeries: TotalReturnSeries): Map<AnalysisHorizon, RiskFreeRateSeries> {
        return AnalysisHorizon.entries.associateWith { horizon ->
            val observationDates = benchmarkSeries.observations
                .takeLast(RecommendationModelPolicy.targetObservations(horizon))
                .map(PerformanceObservation::date)
            riskFreeRateProvider.dailyReturns(
                currency = CNY,
                tenor = riskFreeRateTenor(horizon),
                observationDates = observationDates,
                annualizationFactor = ANNUALIZATION_FACTOR,
            )
        }
    }

    private fun riskFreeRateTenor(horizon: AnalysisHorizon): RiskFreeRateTenor = when (horizon) {
        AnalysisHorizon.SHORT -> RiskFreeRateTenor.THREE_MONTHS
        AnalysisHorizon.MEDIUM -> RiskFreeRateTenor.ONE_YEAR
        AnalysisHorizon.LONG -> RiskFreeRateTenor.THREE_YEARS
    }

    private fun verifyCoverage(
        instrumentType: InstrumentType,
        poolSize: Int,
        scoringResults: List<RecommendationScoringResult>,
    ) {
        val minimumEligibleCount = minOf(MINIMUM_ELIGIBLE_COUNT, poolSize)
        for (result in scoringResults) {
            val eligibleCount = result.candidates.count { candidate ->
                candidate.quality.eligibility != RecommendationEligibility.INELIGIBLE
            }
            val coverage = eligibleCount.toDouble() / poolSize
            check(eligibleCount >= minimumEligibleCount && coverage >= MINIMUM_ELIGIBLE_COVERAGE) {
                "Recommendation coverage is insufficient for $instrumentType: $eligibleCount of $poolSize eligible."
            }
        }
    }

    private fun selectPublishedCandidates(
        instrumentType: InstrumentType,
        candidates: List<RecommendationCandidateSnapshot>,
    ): List<RecommendationCandidateSnapshot> {
        val eligible = candidates.filter { candidate ->
            candidate.quality.eligibility != RecommendationEligibility.INELIGIBLE
        }.sortedBy(RecommendationCandidateSnapshot::rank)
        if (instrumentType != InstrumentType.FUND) {
            return eligible.take(PUBLISHED_CANDIDATES_PER_HORIZON)
        }
        val categoryCounts = hashMapOf<String, Int>()
        val selected = ArrayList<RecommendationCandidateSnapshot>(PUBLISHED_CANDIDATES_PER_HORIZON)
        for (candidate in eligible) {
            val category = candidate.category ?: UNKNOWN_CATEGORY
            val categoryCount = categoryCounts.getOrDefault(category, 0)
            if (categoryCount >= MAXIMUM_FUND_CATEGORY_COUNT) {
                continue
            }
            selected.add(candidate)
            categoryCounts[category] = categoryCount + 1
            if (selected.size == PUBLISHED_CANDIDATES_PER_HORIZON) {
                break
            }
        }
        return selected
    }

    private data class TypeRefreshResult(
        val instrumentType: InstrumentType,
        val candidateCount: Int,
        val publicationStatus: RecommendationPublicationStatus,
    )

    companion object {
        private const val JOB_KEY = "recommendation.refresh"
        private const val DEFAULT_SCHEDULE_KEY = "recommendation.refresh.default"
        private const val DEFAULT_CRON = "0 30 22 * * ?"
        private const val DEFAULT_ZONE = "Asia/Shanghai"
        private const val LONGEST_WINDOW_YEARS = 4L
        private const val PROVISION_BATCH_SIZE = 50
        private const val MINIMUM_ELIGIBLE_COUNT = 20
        private const val MINIMUM_ELIGIBLE_COVERAGE = 0.25
        private const val PUBLISHED_CANDIDATES_PER_HORIZON = 50
        private const val MAXIMUM_FUND_CATEGORY_COUNT = 10
        private const val UNKNOWN_CATEGORY = "unknown"
        private const val CNY = "CNY"
        private const val ANNUALIZATION_FACTOR = 252
        private val CN_ZONE = ZoneId.of(DEFAULT_ZONE)
        private val BENCHMARK_INSTRUMENT_ID = InstrumentId.of(InstrumentType.INDEX, Region.CN, "000300")
        private val REFRESH_TYPES = listOf(InstrumentType.STOCK, InstrumentType.ETF, InstrumentType.FUND)
    }
}
