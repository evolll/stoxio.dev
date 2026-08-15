package com.lamprism.stoxio.network.defense

/**
 * Result of one defense chain step.
 *
 * @author RollW
 */
enum class DefenseStepResult {
    CONTINUE,
    COMPLETED,
    RETRY,
    FAILED,
}
