package com.lamprism.stoxio.agent.history

/**
 * Lifecycle status of a chat message row. Persisted by [name] via JPA `@Enumerated(EnumType.STRING)`.
 *
 * [ACTIVE] rows are part of the user-visible transcript and the model's memory window. [ABORTED] rows
 * were stopped mid-turn by the user: the row is kept for audit (never deleted) but filtered out of
 * both the transcript and the memory window. This is a soft status, in the same spirit as the
 * orthogonal `includedInWindow` flag, rather than a hard delete.
 *
 * @author RollW
 */
enum class ChatMessageStatus {
    ACTIVE,
    ABORTED,
}
