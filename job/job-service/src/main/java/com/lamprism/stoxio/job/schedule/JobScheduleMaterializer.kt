package com.lamprism.stoxio.job.schedule

import com.lamprism.stoxio.job.JobEvent
import java.time.Instant

/**
 * Materializes code-owned schedule declarations when they become relevant to execution.
 *
 * @author RollW
 */
interface JobScheduleMaterializer {

    fun materializeNextTimeDeclaration(before: Instant?)

    fun materializeEventDeclarations(event: JobEvent)
}
