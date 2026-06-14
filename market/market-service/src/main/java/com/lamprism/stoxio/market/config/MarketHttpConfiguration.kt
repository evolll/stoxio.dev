package com.lamprism.stoxio.market.config

import com.lamprism.stoxio.config.ConfigProvider
import org.apache.hc.client5.http.config.RequestConfig
import org.apache.hc.client5.http.impl.classic.HttpClients
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager
import org.apache.hc.core5.util.Timeout
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.MediaType
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory
import org.springframework.http.converter.ByteArrayHttpMessageConverter
import org.springframework.http.converter.StringHttpMessageConverter
import org.springframework.web.client.RestClient

/**
 * Supplies the shared [RestClient] backed by Apache HttpClient 5. Configured with browser-like
 * headers, connection pooling, and sensible timeouts.
 *
 * @author RollW
 */
@Configuration
class MarketHttpConfiguration(
    private val configProvider: ConfigProvider,
) {

    private val log = LoggerFactory.getLogger(MarketHttpConfiguration::class.java)

    @Bean
    fun restClient(): RestClient {
        val connManager = PoolingHttpClientConnectionManager()
        connManager.defaultMaxPerRoute = 10
        connManager.maxTotal = 50

        val httpClient = HttpClients.custom()
            .setConnectionManager(connManager)
            .setDefaultRequestConfig(
                RequestConfig.custom()
                    .setConnectionRequestTimeout(Timeout.ofSeconds(10))
                    .setResponseTimeout(Timeout.ofSeconds(30))
                    .setRedirectsEnabled(true)
                    .build(),
            )
            .build()

        val requestFactory = HttpComponentsClientHttpRequestFactory(httpClient)

        return RestClient.builder()
            .requestFactory(requestFactory)
            .configureMessageConverters { builder ->
                val byteArrayConverter = ByteArrayHttpMessageConverter()
                byteArrayConverter.supportedMediaTypes = listOf(MediaType.ALL)
                builder.withStringConverter(StringHttpMessageConverter(Charsets.UTF_8))
                builder.addCustomConverter(byteArrayConverter)
            }
            .defaultHeader("User-Agent", USER_AGENT)
            .defaultHeader("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3;q=0.7")
            .defaultHeader("Accept-Language", "zh-CN,zh;q=0.9")
            .defaultHeader("Cache-Control", "no-cache")
            .defaultHeader("Pragma", "no-cache")
            .defaultHeader("DNT", "1")
            .defaultHeader("sec-ch-ua", "\"Chromium\";v=\"148\", \"Google Chrome\";v=\"148\", \"Not/A)Brand\";v=\"99\"")
            .defaultHeader("sec-ch-ua-mobile", "?0")
            .defaultHeader("sec-ch-ua-platform", "\"macOS\"")
            .defaultHeader("Sec-Fetch-Dest", "document")
            .defaultHeader("Sec-Fetch-Mode", "navigate")
            .defaultHeader("Sec-Fetch-Site", "none")
            .defaultHeader("Sec-Fetch-User", "?1")
            .defaultHeader("Upgrade-Insecure-Requests", "1")
            .defaultHeader("Connection", "keep-alive")
            .build()
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/148.0.0.0 Safari/537.36"
    }
}
