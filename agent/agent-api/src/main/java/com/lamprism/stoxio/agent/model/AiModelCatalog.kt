package com.lamprism.stoxio.agent.model

/**
 * Maintains the configured AI model catalog without exposing persistence details.
 *
 * @author RollW
 */
interface AiModelCatalog {

    fun list(): List<AiModelCatalogEntry>

    fun find(resourceId: String): AiModelCatalogEntry?

    fun create(configuration: AiModelConfiguration): AiModelCatalogEntry

    fun update(resourceId: String, configuration: AiModelConfiguration): AiModelCatalogEntry

    fun setDefault(resourceId: String): AiModelCatalogEntry

    fun setEnabled(resourceId: String, enabled: Boolean): AiModelCatalogEntry

    fun reorder(resourceIds: List<String>): List<AiModelCatalogEntry>
}
