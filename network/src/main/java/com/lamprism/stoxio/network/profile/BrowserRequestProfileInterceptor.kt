package com.lamprism.stoxio.network.profile

import org.springframework.http.HttpRequest
import org.springframework.http.client.ClientHttpRequestExecution
import org.springframework.http.client.ClientHttpRequestInterceptor
import org.springframework.http.client.ClientHttpResponse

/**
 * Applies the selected browser request profile before an outbound request executes.
 *
 * @author RollW
 */
class BrowserRequestProfileInterceptor(
    private val resolver: BrowserRequestProfileResolver,
) : ClientHttpRequestInterceptor {

    override fun intercept(
        request: HttpRequest,
        body: ByteArray,
        execution: ClientHttpRequestExecution,
    ): ClientHttpResponse {
        resolver.resolve(request.uri.host).applyTo(request.headers)
        return execution.execute(request, body)
    }
}
