package com.lamprism.stoxio.network.health

import org.springframework.stereotype.Component

/**
 * Makes the active source request context available to the synchronous HTTP client.
 *
 * @author RollW
 */
@Component
class SourceRequestContextHolder {

    // TODO: Remove
    private val context = ThreadLocal<SourceRequestContext>()

    fun current(): SourceRequestContext? = context.get()

    fun bind(requestContext: SourceRequestContext) {
        context.set(requestContext)
    }

    fun clear() {
        context.remove()
    }
}
