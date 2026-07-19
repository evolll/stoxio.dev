package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.network.http.ExternalHttpChannelRegistry
import com.lamprism.stoxio.network.http.ExternalHttpRequestFactory
import com.lamprism.stoxio.network.health.SourceRequestContextHolder
import com.lamprism.stoxio.network.profile.BrowserRequestProfileInterceptor
import com.lamprism.stoxio.network.profile.BrowserRequestProfileResolver
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.client.RestClient

/**
 * Supplies the HTTP client used by agent web discovery and page retrieval.
 *
 * @author RollW
 */
@Configuration
class AgentWebHttpConfiguration {

    @Bean(name = ["agentWebRestClient"])
    fun agentWebRestClient(
        channelRegistry: ExternalHttpChannelRegistry,
        contextHolder: SourceRequestContextHolder,
        browserRequestProfileResolver: BrowserRequestProfileResolver,
    ): RestClient {
        return RestClient.builder()
            .requestFactory(ExternalHttpRequestFactory(channelRegistry, contextHolder))
            .requestInterceptor(BrowserRequestProfileInterceptor(browserRequestProfileResolver))
            .build()
    }
}
