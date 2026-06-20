package com.lamprism.stoxio.agent.schedule

/**
 * Lifecycle of a [ScheduledAgentTask].
 *
 * - [PENDING]: armed and waiting for its next fire (the normal resting state of an enabled task).
 * - [RUNNING]: currently firing. Set via a compare-and-set from [PENDING] so a reconcile sweep or a
 *   restart cannot double-fire the same occurrence.
 * - [DONE]: a ONCE task that has fired, or a recurring task that hit its run cap / expiry. Terminal.
 * - [FAILED]: the last fire threw and the task is not retried automatically. Terminal until edited.
 *
 * Orthogonal to the task's `enabled` flag: a disabled task is simply not armed regardless of status.
 *
 * @author RollW
 */
enum class ScheduledTaskStatus {
    PENDING,
    RUNNING,
    DONE,
    FAILED,
}
