package com.lamprism.stoxio.server.web.controller.auth

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.config.ConfigReader
import com.lamprism.stoxio.security.authentication.login.LoginProvider
import com.lamprism.stoxio.security.authentication.login.LoginStrategyType
import com.lamprism.stoxio.security.authentication.registration.RegisterProvider
import com.lamprism.stoxio.security.authentication.registration.RegistrationConfigKeys
import com.lamprism.stoxio.security.authentication.registration.SimpleRegistration
import com.lamprism.stoxio.security.token.AuthorizationTokenManager
import com.lamprism.stoxio.security.token.InheritedAuthorizationScope
import com.lamprism.stoxio.security.token.TokenSubjectSignKeyProvider
import com.lamprism.stoxio.security.token.TokenType
import com.lamprism.stoxio.security.token.UserTokenSubject
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.legal.LegalDocumentStore
import com.lamprism.stoxio.server.web.controller.auth.model.ActivationRequest
import com.lamprism.stoxio.server.web.controller.auth.model.AuthView
import com.lamprism.stoxio.server.web.controller.auth.model.LoginRequest
import com.lamprism.stoxio.server.web.controller.auth.model.RegisterPolicyView
import com.lamprism.stoxio.server.web.controller.auth.model.RegisterRequest
import com.lamprism.stoxio.server.web.controller.auth.model.VerificationRequest
import com.lamprism.stoxio.server.web.controller.user.model.UserView
import com.lamprism.stoxio.user.Role
import com.lamprism.stoxio.user.UserProvider
import jakarta.validation.Valid
import java.time.Duration
import org.springframework.web.bind.annotation.GetMapping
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
    private val userProvider: UserProvider,
    private val configReader: ConfigReader,
    private val legalDocumentStore: LegalDocumentStore,
) {

    /**
     * Verifies credentials via the login strategy and returns a signed JWT plus the caller's
     * identity. The login provider handles password verification, Spring Security authentication,
     * and security context setup.
     */
    @PostMapping("/auth/login")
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
     * (channel switch, invitation check, first-user-becomes-admin), hashes the password, and persists
     * the user. The account starts disabled and is activated through the email link; the first user is
     * promoted and enabled by the interceptor chain.
     */
    @PostMapping("/auth/register")
    fun register(@Valid @RequestBody request: RegisterRequest): HttpResponse<UserView> {
        legalDocumentStore.requireAcceptedRegistrationDocuments(request.acceptedLegalDocuments, request.language)
        val attributedUser = registerProvider.register(
            SimpleRegistration(
                request.username,
                request.password,
                request.email,
                Role.USER,
                false,
                request.invitationCode,
            )
        )
        return HttpResponse.success(UserView.from(attributedUser))
    }

    /**
     * Activates an account from the token carried by the activation email link, marking the user
     * enabled.
     */
    @PostMapping("/auth/register/activation")
    fun activate(@Valid @RequestBody request: ActivationRequest): HttpResponse<Void> {
        registerProvider.verifyRegisterToken(request.token)
        return HttpResponse.success(null)
    }

    /**
     * Resends a fresh verification email to the account with the given address.
     */
    @PostMapping("/auth/register/verification")
    fun resendVerification(@Valid @RequestBody request: VerificationRequest): HttpResponse<Void> {
        val user = userProvider.getUserByEmail(request.email)
        registerProvider.resendRegisterToken(user)
        return HttpResponse.success(null)
    }

    /**
     * Returns the registration policy so the frontend can decide whether to show the register entry,
     * require an invitation code, and whether email activation applies.
     */
    @GetMapping("/auth/register/policy")
    fun policy(): HttpResponse<RegisterPolicyView> {
        val view = RegisterPolicyView(
            registrationEnabled = configReader.get(RegistrationConfigKeys.REGISTRATION_ENABLED, true),
            invitationRequired = configReader.get(RegistrationConfigKeys.INVITATION_REQUIRED, false),
            emailVerificationRequired = configReader.get(
                RegistrationConfigKeys.EMAIL_VERIFICATION_REQUIRED, true
            ),
        )
        return HttpResponse.success(view)
    }
}
