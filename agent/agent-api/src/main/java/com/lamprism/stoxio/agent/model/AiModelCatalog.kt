package com.lamprism.stoxio.agent.model

/**
 * Maintains the configured AI model catalog without exposing persistence details.
 *
 * @author RollW
 */
interface AiModelCatalog {

    fun list(): List<AiModelCatalogEntry>

    fun find(tier: AiModelTier): AiModelCatalogEntry?

    fun configure(tier: AiModelTier, configuration: AiModelConfiguration): AiModelCatalogEntry

    fun changeApiKey(tier: AiModelTier, apiKey: String): AiModelCatalogEntry
}
