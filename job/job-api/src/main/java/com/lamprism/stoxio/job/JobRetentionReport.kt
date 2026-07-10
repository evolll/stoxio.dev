package com.lamprism.stoxio.job

import java.time.Instant

/**
 * Result of pruning old job execution history.
 *
 * @author RollW
 */
data class JobRetentionReport(
    val cutoff: Instant,
    val deletedExecutions: Long,
)
