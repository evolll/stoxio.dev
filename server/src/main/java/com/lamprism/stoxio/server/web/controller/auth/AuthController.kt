package com.lamprism.stoxio.server.web.controller.auth

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.security.authentication.login.LoginProvider
import com.lamprism.stoxio.security.authentication.login.LoginStrategyType
import com.lamprism.stoxio.security.authentication.registration.RegisterProvider
import com.lamprism.stoxio.security.authentication.registration.SimpleRegistration
import com.lamprism.stoxio.security.token.AuthorizationTokenManager
import com.lamprism.stoxio.security.token.InheritedAuthorizationScope
import com.lamprism.stoxio.security.token.TokenSubjectSignKeyProvider
import com.lamprism.stoxio.security.token.TokenType
import com.lamprism.stoxio.security.token.UserTokenSubject
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.auth.model.AuthView
import com.lamprism.stoxio.server.web.controller.auth.model.LoginRequest
import com.lamprism.stoxio.server.web.controller.auth.model.RegisterRequest
import com.lamprism.stoxio.server.web.controller.user.model.UserView
import com.lamprism.stoxio.user.Role
import jakarta.validation.Valid
import java.time.Duration
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody

/**
 * Authentication endpoints. Login and register are open to anonymous callers; every other
 * controller requires an authenticated user.
 *
 * @author RollW
 */
@Api
class AuthController(
    private val loginProvider: LoginProvider,
    private val registerProvider: RegisterProvider,
    private val authorizationTokenManager: AuthorizationTokenManager,
    private val tokenSubjectSignKeyProvider: TokenSubjectSignKeyProvider,
) {

    /**
     * Verifies credentials via the login strategy and returns a signed JWT plus the caller's
     * identity. The login provider handles password verification, Spring Security authentication,
     * and security context setup.
     */
    @PostMapping("/user/login")
    fun login(@Valid @RequestBody request: LoginRequest): HttpResponse<AuthView> {
        val signature = loginProvider.login(
            request.username,
            request.password,
            LoginStrategyType.PASSWORD,
            null,
        )
        val tokenSubject = UserTokenSubject(signature)
        val inheritedScope = InheritedAuthorizationScope.fromSubject(tokenSubject)
        val metadataToken = authorizationTokenManager.createToken(
            tokenSubject,
            tokenSubjectSignKeyProvider,
            TokenType.ACCESS,
            Duration.ofDays(7),
            listOf(inheritedScope),
        )
        return HttpResponse.success(AuthView.from(signature, metadataToken.token))
    }

    /**
     * Creates a new account via the register provider. The provider runs registration interceptors
     * (e.g. first-user-becomes-admin), hashes the password, and persists the user.
     * New users are enabled by default (no email verification flow yet).
     */
    @PostMapping("/user/register")
    fun register(@Valid @RequestBody request: RegisterRequest): HttpResponse<UserView> {
        val attributedUser = registerProvider.register(
            SimpleRegistration(
                request.username,
                request.password,
                request.email,
                Role.USER,
                true,
            )
        )
        return HttpResponse.success(UserView.from(attributedUser))
    }
}
