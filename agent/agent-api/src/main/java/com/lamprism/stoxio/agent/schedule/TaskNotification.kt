package com.lamprism.stoxio.agent.schedule

/**
 * A message a fired task wants delivered to its user. Channel-agnostic: the scheduler produces this,
 * and a [TaskNotifier] routes it to the concrete push channels named in [DeliverySpec]. Kept in
 * agent-api so the scheduler need not depend on the push module — the binding lives at the boundary
 * (the server module), mirroring how registration mail is sent from security-service.
 *
 * @param deliveryId   stable job execution id used to deduplicate persisted notifications.
 * @param userId       recipient.
 * @param title        short heading (notification bell title, email subject).
 * @param body         the message text. For a STATIC_NOTIFY task this is the pre-stored body; for an
 *                     AGENT_RUN task it is the run's summary.
 * @param link         optional canonical instrumentId to deep-link to, or null.
 * @param conversationId for an AGENT_RUN task, the thread the full answer was appended to (so the
 *                     notification can open it); null for STATIC_NOTIFY.
 * @param channels     push-channel names to deliver over (from the task's DeliverySpec).
 *
 * @author RollW
 */
data class TaskNotification(
    val deliveryId: String,
    val userId: Long,
    val title: String,
    val body: String,
    val link: String? = null,
    val conversationId: String? = null,
    val channels: List<String> = listOf(DeliverySpec.CHANNEL_SYSTEM_MESSAGE),
)
