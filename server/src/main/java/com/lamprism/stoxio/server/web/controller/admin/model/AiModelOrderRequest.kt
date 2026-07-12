package com.lamprism.stoxio.server.web.controller.admin.model

/**
 * Complete operator-maintained order of every AI model profile.
 *
 * @author RollW
 */
data class AiModelOrderRequest(
    val resourceIds: List<String>,
)
