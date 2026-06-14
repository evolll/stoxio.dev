package com.lamprism.stoxio.common.i18n

import java.util.Locale
import java.util.MissingResourceException
import java.util.ResourceBundle
import org.springframework.stereotype.Component

/**
 * Resolves localized messages from the "messages" resource bundle. ResourceBundle already caches
 * loaded bundles per locale, so no extra caching is layered on here.
 *
 * @author RollW
 */
@Component
class MessageResolver {

    /**
     * Returns the value for [messageKey] in the bundle for [locale], or null when the bundle or the
     * key is absent.
     */
    fun resolve(messageKey: String, locale: Locale): String? = try {
        val bundle = ResourceBundle.getBundle(BUNDLE_BASE_NAME, locale)
        if (bundle.containsKey(messageKey)) bundle.getString(messageKey) else null
    } catch (ignored: MissingResourceException) {
        null
    }

    /**
     * Tries each locale in preference order and returns the first hit, falling back to null when no
     * locale yields the key.
     */
    fun resolve(messageKey: String, acceptLanguages: List<Locale>): String? {
        for (locale in acceptLanguages) {
            val value = resolve(messageKey, locale)
            if (value != null) {
                return value
            }
        }
        return null
    }

    private companion object {
        const val BUNDLE_BASE_NAME = "messages"
    }
}
