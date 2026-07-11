package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskTrigger
import com.lamprism.stoxio.agent.schedule.TaskTriggerType
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskEntity
import com.lamprism.stoxio.job.JobEventMatcher
import com.lamprism.stoxio.job.JobParameters
import com.lamprism.stoxio.job.JobRuleConfig
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import org.springframework.stereotype.Component

/**
 * Maps agent task configuration into generic job schedule definitions.
 *
 * @author RollW
 */
@Component
class ScheduledAgentTaskJobScheduleFactory {

    fun createDefinition(task: ScheduledAgentTaskEntity): JobScheduleDefinition {
        return JobScheduleDefinition(
            definitionKey = ScheduledAgentTaskJobKeys.definitionKey(task.resourceId),
            jobKey = ScheduledAgentTaskJobKeys.JOB_KEY,
            trigger = toJobTrigger(task.trigger),
            parameters = JobParameters(
                mapOf(ScheduledAgentTaskJobKeys.TASK_ID_PARAMETER to task.resourceId),
            ),
            metadata = JobScheduleMetadata(
                title = task.title,
                attributes = mapOf("kind" to "agent_scheduled_task"),
            ),
            initialFireAt = task.nextFireAt,
        )
    }

    private fun toJobTrigger(trigger: TaskTrigger): JobTrigger {
        return when (trigger.type) {
            TaskTriggerType.ONCE -> JobTrigger(
                type = JobTriggerType.ONCE,
                fireAt = trigger.fireAt,
            )

            TaskTriggerType.CRON -> JobTrigger(
                type = JobTriggerType.CRON,
                cron = trigger.cron,
                zone = trigger.zone,
            )

            TaskTriggerType.INTERVAL -> JobTrigger(
                type = JobTriggerType.INTERVAL,
                fireAt = trigger.fireAt,
                intervalSeconds = trigger.intervalSeconds,
            )

            TaskTriggerType.EVENT -> JobTrigger(
                type = JobTriggerType.EVENT,
                eventType = trigger.eventCondition?.metric?.eventType ?: trigger.eventType,
                eventKey = trigger.eventKey ?: trigger.instrumentId,
                matcher = eventMatcher(trigger),
            )
        }
    }

    private fun eventMatcher(trigger: TaskTrigger): JobEventMatcher? {
        val eventCondition = trigger.eventCondition
        if (eventCondition != null) {
            return JobEventMatcher(
                ruleKey = ScheduledAgentTaskJobKeys.INSTRUMENT_METRIC_MATCHER_KEY,
                config = JobRuleConfig(
                    mapOf(
                        "metric" to eventCondition.metric.name,
                        "comparator" to eventCondition.comparator.name,
                        "threshold" to eventCondition.threshold,
                    ),
                ),
            )
        }
        return priceCrossMatcher(trigger)
    }

    private fun priceCrossMatcher(trigger: TaskTrigger): JobEventMatcher? {
        val comparator = trigger.comparator ?: return null
        val threshold = trigger.threshold ?: return null
        return JobEventMatcher(
            ruleKey = ScheduledAgentTaskJobKeys.PRICE_CROSS_MATCHER_KEY,
            config = JobRuleConfig(
                mapOf(
                    "comparator" to comparator.name,
                    "threshold" to threshold,
                ),
            ),
        )
    }
}
