package com.lamprism.stoxio.agent.schedule

/**
 * Creates, lists, and cancels a user's scheduled tasks. The single entry point for managing tasks —
 * the REST controller and the agent's own scheduling tools both go through it, so denormalized fields
 * (trigger type, event key, the initial fire instant) and timer re-arming stay in one place.
 *
 * @author RollW
 */
interface ScheduledTaskService {

    fun create(command: CreateScheduledTaskCommand): ScheduledTaskView

    fun listForUser(userId: Long): List<ScheduledTaskView>

    fun get(userId: Long, taskId: String): ScheduledTaskView?

    fun listRuns(userId: Long, taskId: String): List<ScheduledTaskRun>

    /** Enables or disables a task, re-arming the timer. A disabled task is never fired. */
    fun setEnabled(userId: Long, taskId: String, enabled: Boolean): ScheduledTaskView?

    /** Cancels (logically removes) a task and re-arms the timer. */
    fun cancel(userId: Long, taskId: String)
}
