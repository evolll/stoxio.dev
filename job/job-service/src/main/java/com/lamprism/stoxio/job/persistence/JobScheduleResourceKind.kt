package com.lamprism.stoxio.job.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object JobScheduleResourceKind : SystemResourceKind {
    override fun getName(): String = "job_schedule"

    override fun getAliases(): List<String> = emptyList()
}
