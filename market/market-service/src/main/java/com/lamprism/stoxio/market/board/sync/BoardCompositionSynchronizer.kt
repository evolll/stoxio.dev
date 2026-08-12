package com.lamprism.stoxio.market.board.sync

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.network.health.SourceFailureKind
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Selects the first complete board source and persists its full membership snapshot.
 *
 * @author RollW
 */
@Component
class BoardCompositionSynchronizer(
    private val sources: List<BoardCompositionSource>,
    private val snapshotWriter: BoardCompositionSnapshotWriter,
    private val sourceHealth: MarketSourceHealth,
    private val compositionAvailability: BoardCompositionAvailability,
) {

    private val logger = LoggerFactory.getLogger(BoardCompositionSynchronizer::class.java)
    private val synchronizations = ConcurrentHashMap<String, CompletableFuture<Boolean>>()
    private val failedSynchronizations: Cache<String, Boolean> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(FAILURE_BACKOFF_MINUTES))
        .maximumSize(1)
        .build()

    /**
     * Ensures one complete China membership snapshot is available without allowing concurrent
     * detail requests to launch duplicate full-market synchronizations.
     */
    fun ensureSynchronized(): Boolean {
        if (failedSynchronizations.getIfPresent(CHINA_SYNC_KEY) == true) {
            return false
        }
        val leader = CompletableFuture<Boolean>()
        val activeSynchronization = synchronizations.putIfAbsent(CHINA_SYNC_KEY, leader)
        if (activeSynchronization != null) {
            return awaitSynchronization(activeSynchronization)
        }
        try {
            if (compositionAvailability.hasCompleteChinaMemberships()) {
                leader.complete(true)
                return true
            }
            synchronize()
            val synchronized = compositionAvailability.hasCompleteChinaMemberships()
            recordSynchronizationResult(synchronized)
            leader.complete(synchronized)
            return synchronized
        } catch (cause: RuntimeException) {
            failedSynchronizations.put(CHINA_SYNC_KEY, true)
            leader.complete(false)
            logger.warn("Complete China board composition synchronization failed", cause)
            return false
        } finally {
            synchronizations.remove(CHINA_SYNC_KEY, leader)
        }
    }

    fun synchronize(): BoardCompositionSyncReport {
        require(sources.isNotEmpty()) {
            "At least one board composition source must be configured."
        }
        for (source in sources) {
            val permit = sourceHealth.tryAcquire(source.sourceName) ?: continue
            val loaded = runCatching { source.fetch(permit.requestContext) }
            if (loaded.isFailure) {
                sourceHealth.recordFailure(permit, SourceFailureKind.INVALID_RESPONSE)
                logger.warn("Board composition source {} failed", source.sourceName, loaded.exceptionOrNull())
                continue
            }
            val observations = loaded.getOrThrow()
            if (observations.isEmpty()) {
                sourceHealth.recordFailure(permit, SourceFailureKind.INVALID_RESPONSE)
                continue
            }
            sourceHealth.recordSuccess(permit)
            snapshotWriter.replace(source.provider, source.quality, observations)
            compositionAvailability.invalidate()
            return BoardCompositionSyncReport(
                sourceName = source.sourceName,
                boardCount = observations.size,
                membershipCount = observations.sumOf { observation -> observation.constituents.size },
            )
        }
        error("No complete board composition source is currently available.")
    }

    private fun recordSynchronizationResult(synchronized: Boolean) {
        if (synchronized) {
            failedSynchronizations.invalidate(CHINA_SYNC_KEY)
        } else {
            failedSynchronizations.put(CHINA_SYNC_KEY, true)
        }
    }

    private fun awaitSynchronization(synchronization: CompletableFuture<Boolean>): Boolean {
        return try {
            synchronization.get(SYNCHRONIZATION_WAIT_SECONDS, TimeUnit.SECONDS)
        } catch (cause: InterruptedException) {
            Thread.currentThread().interrupt()
            logger.warn("Interrupted while waiting for China board composition synchronization", cause)
            false
        } catch (_: TimeoutException) {
            false
        } catch (cause: ExecutionException) {
            logger.warn("China board composition synchronization failed while waiting", cause)
            false
        }
    }

    companion object {
        private const val CHINA_SYNC_KEY = "cn"
        private const val FAILURE_BACKOFF_MINUTES = 5L
        private const val SYNCHRONIZATION_WAIT_SECONDS = 90L
    }
}
