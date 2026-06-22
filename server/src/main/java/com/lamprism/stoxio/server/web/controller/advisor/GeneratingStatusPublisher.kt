package com.lamprism.stoxio.server.web.controller.advisor

/**
 * Publishes a user's current "generating" status (which of their conversations are producing an
 * answer) onto the user event bus. Called when a generation starts, finishes, or is stopped so every
 * subscribed tab and device updates its sidebar, and once when a new subscription is established.
 *
 * @author RollW
 */
interface GeneratingStatusPublisher {

    /**
     * Pushes [userId]'s current generating set to all of their event subscriptions.
     */
    fun publishFor(userId: Long)
}
