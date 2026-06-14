package com.lamprism.stoxio.server.web.controller.auth.model

import com.lamprism.stoxio.security.authentication.UserInfoSignature
import com.lamprism.stoxio.user.Role

/**
 * Authentication view returned by login. Carries the signed token plus the minimal identity the
 * client needs, and never exposes secret material.
 *
 * @author RollW
 */
data class AuthView(
    val userId: Long,
    val username: String,
    val role: Role,
    val token: String,
) {
    companion object {

        @JvmStatic
        fun from(signature: UserInfoSignature, token: String): AuthView {
            return AuthView(
                userId = signature.userId,
                username = signature.username,
                role = signature.role,
                token = token,
            )
        }
    }
}
