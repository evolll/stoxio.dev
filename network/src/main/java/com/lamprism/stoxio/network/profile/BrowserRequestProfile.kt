package com.lamprism.stoxio.network.profile

import org.springframework.http.HttpHeaders

/**
 * Coherent browser request headers applied as one outbound request profile.
 *
 * @author RollW
 */
class BrowserRequestProfile(
    private val headers: Map<String, String>,
) {

    fun applyTo(target: HttpHeaders) {
        for ((name, value) in headers) {
            target.set(name, value)
        }
    }
}
