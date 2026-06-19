package com.lamprism.stoxio.server.web.controller.advisor.model

import jakarta.validation.constraints.NotBlank

/**
 * Request to switch the active branch of a conversation: [messageId] is the edit version (a user
 * message) to make the selected one in its sibling group. The user identity comes from the token.
 *
 * @author RollW
 */
data class SwitchBranchRequest(
    @field:NotBlank
    val messageId: String,
)
