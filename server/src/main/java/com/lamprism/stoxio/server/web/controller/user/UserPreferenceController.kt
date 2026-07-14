package com.lamprism.stoxio.server.web.controller.user

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.security.authorization.PrivilegedUser
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.user.PreferenceKeys
import com.lamprism.stoxio.user.UserPreferenceProvider
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody

/**
 * Self-service preference endpoints. Returns and accepts a flat key-value map.
 *
 * @author RollW
 */
@Api
class UserPreferenceController(
    private val userPreferenceProvider: UserPreferenceProvider,
) {

    @GetMapping("/user/preferences")
    fun preferences(@AuthenticationPrincipal user: PrivilegedUser): HttpResponse<Map<String, String>> {
        return HttpResponse.success(publicPreferences(user.userId))
    }

    @PutMapping("/user/preferences")
    fun updatePreferences(
        @RequestBody body: Map<String, String>,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<Map<String, String>> {
        for ((key, value) in body) {
            if (key in ALLOWED_KEYS) {
                userPreferenceProvider.set(user.userId, key, value)
            }
        }
        return HttpResponse.success(publicPreferences(user.userId))
    }

    private fun publicPreferences(userId: Long): Map<String, String> =
        userPreferenceProvider.getAll(userId).filterKeys { key -> key in ALLOWED_KEYS }

    companion object {
        private val ALLOWED_KEYS = setOf(
            PreferenceKeys.LANGUAGE,
            PreferenceKeys.CURRENCY,
        )
    }
}
