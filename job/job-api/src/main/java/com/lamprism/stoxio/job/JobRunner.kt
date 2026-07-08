package com.lamprism.stoxio.job

/**
 * Executes one code-owned job definition.
 *
 * @author RollW
 */
interface JobRunner {
    val definition: JobDefinition

    fun run(context: JobContext): JobResult
}
