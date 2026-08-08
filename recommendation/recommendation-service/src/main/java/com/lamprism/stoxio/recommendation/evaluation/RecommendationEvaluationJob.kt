package com.lamprism.stoxio.recommendation.evaluation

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
import com.lamprism.stoxio.market.performance.TotalReturnSeries
import com.lamprism.stoxio.market.performance.TotalReturnSeriesProvisioner
import com.lamprism.stoxio.recommendation.RecommendationCandidateSnapshot
import com.lamprism.stoxio.recommendation.RecommendationEvaluationSnapshot
import com.lamprism.stoxio.recommendation.capacity.RecommendationCapacityGuard
import com.lamprism.stoxio.recommendation.capacity.RecommendationCapacityStatus
import com.lamprism.stoxio.recommendation.persistence.RecommendationEditionEntity
import com.lamprism.stoxio.recommendation.persistence.RecommendationEditionRepository
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Evaluates matured published candidates with bounded catch-up and idempotent edition writes.
 *
 * @author RollW
 */
@Service
class RecommendationEvaluationJob(
    private val editionRepository: RecommendationEditionRepository,
    private val totalReturnSeriesProvisioner: TotalReturnSeriesProvisioner,
    private val evaluationWriter: RecommendationEvaluationWriter,
    private val capacityGuard: RecommendationCapacityGuard,
    private val clock: Clock,
) : JobRunner, JobScheduleContributor {

    private val logger = LoggerFactory.getLogger(RecommendationEvaluationJob::class.java)
    private val forwardReturnEvaluator = ForwardReturnEvaluator()

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Recommendation Forward Evaluation",
        description = "Evaluates matured published recommendation outcomes.",
    )

    override fun schedules(): List<JobScheduleDefinition> = listOf(
        JobScheduleDefinition(
            definitionKey = DEFAULT_SCHEDULE_KEY,
            jobKey = JOB_KEY,
            trigger = JobTrigger(
                type = JobTriggerType.CRON,
                cron = DEFAULT_CRON,
                zone = DEFAULT_ZONE,
            ),
            metadata = JobScheduleMetadata(
                title = "Recommendation forward evaluation",
                description = "Daily evaluation of matured recommendation editions.",
            ),
        ),
    )

    override fun run(context: JobContext): JobResult {
        val capacity = capacityGuard.snapshot()
        if (capacity.status >= RecommendationCapacityStatus.PROTECTION) {
            return JobResult(
                summary = "Recommendation evaluation skipped by storage protection.",
                metrics = mapOf("capacityStatus" to capacity.status.name),
            )
        }
        val today = LocalDate.now(clock.withZone(CN_ZONE))
        val lookbackDays = lookbackDays(context)
        var scannedEditionCount = 0
        var updatedEditionCount = 0
        var evaluationCount = 0
        val failures = linkedMapOf<String, String>()
        for (instrumentType in INSTRUMENT_TYPES) {
            for (maturityMonths in MATURITY_MONTHS) {
                val endDate = today.minusMonths(maturityMonths.toLong())
                val startDate = endDate.minusDays(lookbackDays)
                val editions = editionRepository.findByDataDateRange(instrumentType, startDate, endDate)
                for (edition in editions) {
                    scannedEditionCount += 1
                    runCatching { evaluate(edition, maturityMonths, today) }
                        .onSuccess { count ->
                            if (count > 0) {
                                updatedEditionCount += 1
                                evaluationCount += count
                            }
                        }
                        .onFailure { cause ->
                            val key = "${edition.resourceId}:$maturityMonths"
                            failures[key] = cause.message ?: cause::class.java.simpleName
                            logger.error(
                                "Recommendation evaluation failed for {} at {} months",
                                edition.resourceId,
                                maturityMonths,
                                cause
                            )
                        }
                }
            }
        }
        return JobResult(
            summary = "Recommendation evaluation updated $updatedEditionCount editions.",
            metrics = mapOf(
                "scannedEditionCount" to scannedEditionCount,
                "updatedEditionCount" to updatedEditionCount,
                "evaluationCount" to evaluationCount,
                "failureCount" to failures.size,
            ),
            output = mapOf(
                "evaluationDate" to today.toString(),
                "lookbackDays" to lookbackDays,
                "failures" to failures,
            ),
        )
    }

    private fun evaluate(
        edition: RecommendationEditionEntity,
        maturityMonths: Int,
        today: LocalDate,
    ): Int {
        check(capacityGuard.snapshot().status < RecommendationCapacityStatus.PROTECTION) {
            "Recommendation evaluation stopped by storage protection."
        }
        val existingKeys = edition.evaluationPayload.evaluations.mapTo(hashSetOf()) { evaluation ->
            EvaluationKey(evaluation.instrumentId, evaluation.horizon.ordinal, evaluation.maturityMonths)
        }
        val pending = edition.snapshotPayload.candidates.filter { candidate ->
            EvaluationKey(candidate.instrumentId, candidate.horizon.ordinal, maturityMonths) !in existingKeys
        }
        if (pending.isEmpty()) {
            return 0
        }
        val startDate = edition.dataDate.minusDays(SERIES_SEED_DAYS)
        val benchmark = totalReturnSeriesProvisioner.provision(
            listOf(BENCHMARK_INSTRUMENT_ID),
            startDate,
            today,
        ).single()
        val seriesById = HashMap<String, TotalReturnSeries>()
        val instrumentIds = pending.map { candidate -> InstrumentId.parse(candidate.instrumentId) }
            .distinctBy(InstrumentId::canonical)
        for (batch in instrumentIds.chunked(PROVISION_BATCH_SIZE)) {
            totalReturnSeriesProvisioner.provision(batch, startDate, today).forEach { series ->
                seriesById[series.instrumentId.canonical] = series
            }
        }
        val evaluations = pending.mapNotNull { candidate ->
            evaluation(candidate, maturityMonths, edition.dataDate, seriesById, benchmark)
        }
        if (evaluations.isEmpty()) {
            return 0
        }
        return when (evaluationWriter.updateAll(edition.resourceId, evaluations)) {
            RecommendationEvaluationWriteStatus.UPDATED -> evaluations.size
            RecommendationEvaluationWriteStatus.UNCHANGED -> 0
            else -> error("Recommendation evaluation write failed for ${edition.resourceId}.")
        }
    }

    private fun evaluation(
        candidate: RecommendationCandidateSnapshot,
        maturityMonths: Int,
        recommendationDate: LocalDate,
        seriesById: Map<String, TotalReturnSeries>,
        benchmark: TotalReturnSeries,
    ): RecommendationEvaluationSnapshot? {
        val series = seriesById[candidate.instrumentId] ?: return null
        return forwardReturnEvaluator.evaluate(
            instrumentId = candidate.instrumentId,
            horizon = candidate.horizon,
            maturityMonths = maturityMonths,
            recommendationDate = recommendationDate,
            candidateSeries = series,
            benchmarkSeries = benchmark,
        )
    }

    private fun lookbackDays(context: JobContext): Long {
        val configured = (context.parameters.values[LOOKBACK_DAYS_PARAMETER] as? Number)?.toLong()
            ?: DEFAULT_LOOKBACK_DAYS
        return configured.coerceIn(MINIMUM_LOOKBACK_DAYS, MAXIMUM_LOOKBACK_DAYS)
    }

    private data class EvaluationKey(
        val instrumentId: String,
        val horizonOrdinal: Int,
        val maturityMonths: Int,
    )

    companion object {
        private const val JOB_KEY = "recommendation.evaluation"
        private const val DEFAULT_SCHEDULE_KEY = "recommendation.evaluation.default"
        private const val DEFAULT_CRON = "0 30 23 * * ?"
        private const val DEFAULT_ZONE = "Asia/Shanghai"
        private const val LOOKBACK_DAYS_PARAMETER = "lookbackDays"
        private const val DEFAULT_LOOKBACK_DAYS = 45L
        private const val MINIMUM_LOOKBACK_DAYS = 1L
        private const val MAXIMUM_LOOKBACK_DAYS = 3_650L
        private const val SERIES_SEED_DAYS = 14L
        private const val PROVISION_BATCH_SIZE = 50
        private val CN_ZONE = ZoneId.of(DEFAULT_ZONE)
        private val MATURITY_MONTHS = listOf(1, 3, 6, 12, 24, 36)
        private val INSTRUMENT_TYPES = listOf(InstrumentType.STOCK, InstrumentType.ETF, InstrumentType.FUND)
        private val BENCHMARK_INSTRUMENT_ID = InstrumentId.of(InstrumentType.INDEX, Region.CN, "000300")
    }
}
