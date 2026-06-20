package com.lamprism.stoxio.agent.model

/**
 * Read access to the AI model catalog. Service layer consumes this interface; the implementation
 * reads from the persistence layer and returns domain models, never entities.
 *
 * @author RollW
 */
interface AiModelProvider {

    /**
     * Every user-visible enabled tier, ordered from cheapest to most capable. The result carries
     * the resource-id, tier, and context window; the backing model's connection details
     * (provider, key, model name) require an explicit {@link #resolve)} call and are never shown
     * to users.
     */
    fun listEnabled(): List<AiModelInfo>

    /**
     * The info for a single tier, or {@code null} when the tier is absent or disabled.
     */
    fun listForTier(tier: AiModelTier): AiModelInfo?

    /**
     * The connection details of the model backing {@code tier}, or {@code null} when the tier is
     * not available or not enabled.
     */
    fun resolve(tier: AiModelTier): ModelConnection?
}
