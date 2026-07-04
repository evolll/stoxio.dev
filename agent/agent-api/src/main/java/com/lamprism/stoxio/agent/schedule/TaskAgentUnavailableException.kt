package com.lamprism.stoxio.agent.schedule

/**
 * Raised when an AGENT_RUN task cannot be executed by the current deployment.
 *
 * @author RollW
 */
class TaskAgentUnavailableException(message: String) : RuntimeException(message)
