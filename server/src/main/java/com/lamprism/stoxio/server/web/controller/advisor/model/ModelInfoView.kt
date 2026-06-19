package com.lamprism.stoxio.server.web.controller.advisor.model

/**
 * Public model info for the chat UI: the active model name and its context window in tokens, used to
 * render the context-usage display (usage percentage = last turn's input tokens / [contextWindow]).
 *
 * @author RollW
 */
data class ModelInfoView(
    val modelName: String,
    val contextWindow: Int,
)
