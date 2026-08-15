package com.lamprism.stoxio.server.web.controller.credit.model

/**
 * Raw versioned strategy payload used by the operator editor. The server parses and validates it
 * before storage, so the JSON text is never evaluated as code.
 *
 * @author RollW
 */
data class AiCreditStrategyJsonRequest(
    val json: String,
)
