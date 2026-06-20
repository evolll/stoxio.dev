package com.lamprism.stoxio.agent.model

/**
 * The connection details of a model backing a tier. Internal to the agent layer; never exposed to
 * clients. Carried as a domain model so the service layer stays free of the persistence entity.
 *
 * @author RollW
 */
data class ModelConnection(
    val baseUrl: String,
    val apiKey: String,
    val modelName: String,
)
