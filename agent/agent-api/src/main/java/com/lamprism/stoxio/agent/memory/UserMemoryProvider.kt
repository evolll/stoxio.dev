package com.lamprism.stoxio.agent.memory

/**
 * Read access to a user's durable advisor memory. Returns domain models, not persistence entities.
 *
 * @author RollW
 */
interface UserMemoryProvider {

    /**
     * Lists every memory entry for [userId], most recently updated first.
     */
    fun listForUser(userId: Long): List<UserMemory>
}
