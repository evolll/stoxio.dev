package com.lamprism.stoxio.agent.runtime

import dev.langchain4j.agent.tool.ReturnBehavior

/**
 * Outcome of executing one model-requested tool batch.
 *
 * @author RollW
 */
internal class AdvisorToolExecutionBatch(
    val anyToolErrored: Boolean,
    val returnBehaviors: List<ReturnBehavior>,
)
