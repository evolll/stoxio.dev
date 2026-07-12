package com.lamprism.stoxio.agent.model

/**
 * Read access to the AI model catalog. Service layer consumes this interface; the implementation
 * reads from the persistence layer and returns domain models, never entities.
 *
 * @author RollW
 */
interface AiModelProvider {

    /**
     * Every user-visible enabled profile, ordered by the operator-maintained position. The backing
     * connection details require an explicit {@link #resolve(String)} call and are never shown to
     * users.
     */
    fun listEnabled(): List<AiModelInfo>

    fun defaultEnabled(): AiModelInfo?

    fun requireEnabled(resourceId: String): AiModelInfo

    /**
     * The connection details of a profile, or {@code null} when it is not available or disabled.
     */
    fun resolve(resourceId: String): AiModelRuntimeConfiguration?
}
