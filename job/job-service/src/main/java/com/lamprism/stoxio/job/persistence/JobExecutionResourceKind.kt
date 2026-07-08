package com.lamprism.stoxio.job.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object JobExecutionResourceKind : SystemResourceKind {
    override fun getName(): String = "job_execution"

    override fun getAliases(): List<String> = emptyList()
}
