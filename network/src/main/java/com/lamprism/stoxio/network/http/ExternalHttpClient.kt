package com.lamprism.stoxio.network.http

import com.lamprism.stoxio.network.health.SourceRequestContext
import org.springframework.web.client.RestClient

/**
 * Creates outbound requests with an optional source request context.
 *
 * @author RollW
 */
class ExternalHttpClient(
    private val restClient: RestClient,
) {

    fun get(context: SourceRequestContext? = null): RestClient.RequestHeadersUriSpec<*> {
        return restClient.get().apply { attachContext(this, context) }
    }

    fun post(context: SourceRequestContext? = null): RestClient.RequestBodyUriSpec {
        return restClient.post().apply { attachContext(this, context) }
    }

    fun put(context: SourceRequestContext? = null): RestClient.RequestBodyUriSpec {
        return restClient.put().apply { attachContext(this, context) }
    }

    fun patch(context: SourceRequestContext? = null): RestClient.RequestBodyUriSpec {
        return restClient.patch().apply { attachContext(this, context) }
    }

    fun delete(context: SourceRequestContext? = null): RestClient.RequestHeadersUriSpec<*> {
        return restClient.delete().apply { attachContext(this, context) }
    }

    private fun attachContext(
        request: RestClient.RequestHeadersSpec<*>,
        context: SourceRequestContext?,
    ) {
        if (context != null) {
            request.attribute(ExternalHttpRequestAttributes.SOURCE_REQUEST_CONTEXT, context)
        }
    }
}
