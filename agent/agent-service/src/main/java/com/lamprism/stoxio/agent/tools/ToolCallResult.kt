package com.lamprism.stoxio.agent.tools

/**
 * Uniform envelope for every tool result returned to the LLM, keeping a rejected call clearly apart
 * from real data.
 *
 * Exactly one side is set: [data] on success, [error] on a rejected or failed call. Carrying the
 * error here rather than as a field inside each payload means the data classes stay pure (no zeroed
 * placeholder fields the model might mistake for real values), and the model has one consistent rule
 * across all tools: a non-null [error] means the call did not succeed and the arguments should be
 * corrected, otherwise read [data].
 *
 * @param T the success payload type
 * @param data the result when the call succeeded, otherwise null
 * @param error a model readable explanation when the call was rejected or failed, otherwise null
 *
 * @author RollW
 */
data class ToolCallResult<T>(
    val data: T?,
    val error: String?,
) {

    companion object {

        /**
         * Builds a successful result carrying [data].
         */
        @JvmStatic
        fun <T> ok(data: T): ToolCallResult<T> = ToolCallResult(data, null)

        /**
         * Builds a rejected result carrying a model readable [message] and no data.
         */
        @JvmStatic
        fun <T> fail(message: String): ToolCallResult<T> = ToolCallResult(null, message)
    }
}
