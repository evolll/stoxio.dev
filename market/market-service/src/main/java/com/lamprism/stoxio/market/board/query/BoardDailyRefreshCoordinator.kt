package com.lamprism.stoxio.market.board.query

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.schedule.BoardDailyScheduler
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Coalesces bounded on-demand board daily refreshes initiated by read-side queries.
 *
 * @author RollW
 */
@Component
class BoardDailyRefreshCoordinator(
    private val boardDailyScheduler: BoardDailyScheduler,
) {

    private val logger = LoggerFactory.getLogger(BoardDailyRefreshCoordinator::class.java)
    private val refreshes = ConcurrentHashMap<String, CompletableFuture<Unit>>()
    private val recentRefreshes: Cache<String, Boolean> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(REFRESH_INTERVAL_MINUTES))
        .maximumSize(MAX_RECENT_REFRESHES)
        .build()

    fun refreshBoard(boardId: String) {
        refresh(BOARD_KEY_PREFIX + boardId) {
            boardDailyScheduler.collectLatest(boardId)
        }
    }

    fun refreshRegion(region: Region) {
        if (region == Region.GLOBAL) {
            return
        }
        refresh(REGION_KEY_PREFIX + region.name) {
            boardDailyScheduler.collectLatest(region)
        }
    }

    private fun refresh(key: String, action: () -> Boolean) {
        if (recentRefreshes.getIfPresent(key) == true) {
            return
        }
        val leader = CompletableFuture<Unit>()
        val activeRefresh = refreshes.putIfAbsent(key, leader)
        if (activeRefresh != null) {
            await(activeRefresh)
            return
        }
        var refreshed = false
        try {
            refreshed = action()
            leader.complete(Unit)
        } catch (cause: RuntimeException) {
            leader.completeExceptionally(cause)
            logger.warn(
                "On-demand board daily refresh failed for {}: {}",
                key,
                cause.message ?: cause.javaClass.simpleName,
            )
        } finally {
            if (refreshed) {
                recentRefreshes.put(key, true)
            }
            refreshes.remove(key, leader)
        }
    }

    private fun await(refresh: CompletableFuture<Unit>) {
        try {
            refresh.get(REFRESH_WAIT_SECONDS, TimeUnit.SECONDS)
        } catch (cause: InterruptedException) {
            Thread.currentThread().interrupt()
            logger.warn("Interrupted while waiting for an on-demand board daily refresh", cause)
        } catch (_: TimeoutException) {
            return
        } catch (cause: ExecutionException) {
            logger.debug("Concurrent on-demand board daily refresh failed", cause)
        }
    }

    companion object {
        private const val BOARD_KEY_PREFIX = "board:"
        private const val REGION_KEY_PREFIX = "region:"
        private const val REFRESH_INTERVAL_MINUTES = 5L
        private const val REFRESH_WAIT_SECONDS = 30L
        private const val MAX_RECENT_REFRESHES = 256L
    }
}
