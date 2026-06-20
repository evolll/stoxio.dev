package com.lamprism.stoxio.server.web.controller.auth.model

/**
 * Registration policy the frontend reads to decide whether to show the register entry, require an
 * invitation code, and whether email activation is part of the flow.
 *
 * @author RollW
 */
data class RegisterPolicyView(
    val registrationEnabled: Boolean,
    val invitationRequired: Boolean,
    val emailVerificationRequired: Boolean,
)
