package com.lamprism.stoxio.agent.schedule

/**
 * Delivers a fired task's [TaskNotification] to the user over the requested channels. Defined here so
 * the scheduler stays free of the push module; the real implementation lives in the server module and
 * routes to the push strategies (the in-app notification bell via SYSTEM_MESSAGE, email, etc.).
 *
 * The scheduler ships a no-op default ([LoggingTaskNotifier]) so the scheduling core compiles and runs
 * before delivery is wired; the server's implementation supersedes it.
 *
 * @author RollW
 */
interface TaskNotifier {

    fun notify(notification: TaskNotification): TaskNotificationDelivery
}
