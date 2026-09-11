package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskAgentRunner
import com.lamprism.stoxio.agent.schedule.TaskDeliveryChannelAvailability
import com.lamprism.stoxio.agent.schedule.TaskNotifier
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Registers the scheduling seams' fallback implementations, each only when no real one is present, so
 * the scheduling core compiles and runs standalone. The server module supplies a push-backed
 * [TaskNotifier], and the agent service supplies a headless [TaskAgentRunner]; either, when present,
 * wins over these.
 *
 * @author RollW
 */
@Configuration
class TaskSchedulingFallbackConfig {

    @Bean
    @ConditionalOnMissingBean(TaskNotifier::class)
    fun loggingTaskNotifier(): TaskNotifier = LoggingTaskNotifier()

    @Bean
    @ConditionalOnMissingBean(TaskAgentRunner::class)
    fun unavailableTaskAgentRunner(): TaskAgentRunner = UnavailableTaskAgentRunner()

    @Bean
    @ConditionalOnMissingBean(TaskDeliveryChannelAvailability::class)
    fun defaultTaskDeliveryChannelAvailability(): TaskDeliveryChannelAvailability =
        DefaultTaskDeliveryChannelAvailability()
}
