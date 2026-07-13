package com.lamprism.stoxio.job.execution

import com.lamprism.stoxio.job.JobRunner
import org.springframework.stereotype.Component

/**
 * In-memory registry of code-owned job runners.
 *
 * @author RollW
 */
@Component
class JobRunnerRegistry(
    runners: List<JobRunner>,
) {
    private val runnersByKey: Map<String, JobRunner>

    init {
        val indexed = linkedMapOf<String, JobRunner>()
        runners.forEach { runner ->
            val key = runner.definition.key
            require(key.isNotBlank()) { "Job definition key must not be blank." }
            val previous = indexed.putIfAbsent(key, runner)
            require(previous == null) { "Duplicate job definition key: $key" }
        }
        runnersByKey = indexed
    }

    fun find(jobKey: String): JobRunner? {
        return runnersByKey[jobKey]
    }

    fun requireRunner(jobKey: String): JobRunner {
        return find(jobKey) ?: throw IllegalStateException("No job runner registered for $jobKey.")
    }
}
