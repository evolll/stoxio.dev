/*
 * Copyright (C) 2023-2026 RollW
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.lamprism.stoxio.server.web.configuration;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.lamprism.stoxio.config.AttributedConfigSpecification;
import com.lamprism.stoxio.config.ConfigReader;
import com.lamprism.stoxio.server.system.server.ServerConfigKeys;
import com.lamprism.stoxio.web.ExternalEndpointProvider;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import space.lingu.Nullable;

import java.time.Duration;

/**
 * Resolves the external API and web endpoints. Uses the explicitly configured address when present,
 * otherwise infers {@code scheme://host[:port]} from the current request (or a captured async
 * context, for work that runs off the request thread such as sending activation mail), falling back
 * to the configured bind host/port.
 *
 * @author RollW
 */
@Component
public class AutoInferredAddressProvider implements ExternalEndpointProvider {
    private static final Logger logger = LoggerFactory.getLogger(AutoInferredAddressProvider.class);

    private final ConfigReader configReader;

    private static final ThreadLocal<AsyncContext> asyncContext = new ThreadLocal<>();

    private final Cache<String, String> cache = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofMinutes(10))
            .maximumSize(100)
            .build();

    public AutoInferredAddressProvider(ConfigReader configReader) {
        this.configReader = configReader;
    }

    @Override
    public String getExternalApiEndpoint() {
        String configured = configReader.get(ServerConfigKeys.HTTP_EXTERNAL_API_ADDRESS);
        if (StringUtils.isBlank(configured)) {
            logger.debug("API external address not configured, using inherited.");
            return resolveAddress(ServerConfigKeys.HTTP_EXTERNAL_API_ADDRESS,
                    ServerConfigKeys.HTTP_EXTERNAL_ADDRESS_INHERITED);
        }
        return resolveAddress(ServerConfigKeys.HTTP_EXTERNAL_API_ADDRESS, configured);
    }

    @Override
    public String getExternalWebEndpoint() {
        String configured = configReader.get(ServerConfigKeys.HTTP_EXTERNAL_WEB_ADDRESS);
        if (StringUtils.isBlank(configured)) {
            return getExternalApiEndpoint();
        }
        if (ServerConfigKeys.HTTP_EXTERNAL_ADDRESS_INHERITED.equals(configured)) {
            return getExternalApiEndpoint();
        }
        return resolveAddress(ServerConfigKeys.HTTP_EXTERNAL_WEB_ADDRESS, configured);
    }

    /**
     * Resolve an address, using the explicit value when given or inferring it (with caching) when
     * the inherited sentinel is supplied.
     */
    private String resolveAddress(AttributedConfigSpecification<String, String> configKey, String configured) {
        if (!ServerConfigKeys.HTTP_EXTERNAL_ADDRESS_INHERITED.equals(configured)) {
            return normalizeAddress(configured);
        }

        String cacheKey = configKey.getKey().getName() + "_" + getContextSignature();
        String cached = cache.getIfPresent(cacheKey);
        if (cached != null) {
            return cached;
        }

        String resolved = resolveFromCurrentContext();
        if (resolved == null) {
            resolved = buildFallbackAddress();
        }

        cache.put(cacheKey, resolved);
        return resolved;
    }

    @Nullable
    private String resolveFromCurrentContext() {
        HttpServletRequest request = getCurrentRequest();
        if (request != null) {
            return buildAddress(request.getScheme(), request.getServerName(), request.getServerPort());
        }

        AsyncContext context = asyncContext.get();
        if (context != null) {
            return buildAddress(context.scheme, context.host, context.port);
        }

        return null;
    }

    @Nullable
    private String buildAddress(String scheme, String host, int port) {
        if (scheme == null || host == null) {
            return null;
        }

        boolean isDefaultPort = ("http".equals(scheme) && port == 80) ||
                ("https".equals(scheme) && port == 443);

        return isDefaultPort ?
                scheme + "://" + host :
                scheme + "://" + host + ":" + port;
    }

    private String buildFallbackAddress() {
        String host = configReader.get(ServerConfigKeys.HTTP_HOST);
        Integer port = configReader.get(ServerConfigKeys.HTTP_PORT);

        String scheme = "http";
        String hostname = StringUtils.isNotEmpty(host) ? host : "localhost";
        int actualPort = (port != null && port > 0) ? port : 6800;

        return buildAddress(scheme, hostname, actualPort);
    }

    @Nullable
    private HttpServletRequest getCurrentRequest() {
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            return attrs != null ? attrs.getRequest() : null;
        } catch (IllegalStateException e) {
            return null;
        }
    }

    private String getContextSignature() {
        HttpServletRequest request = getCurrentRequest();
        if (request != null) {
            return request.getScheme() + "_" + request.getServerName() + "_" + request.getServerPort();
        }

        AsyncContext context = asyncContext.get();
        if (context != null) {
            return context.scheme + "_" + context.host + "_" + context.port;
        }

        return "default";
    }

    private String normalizeAddress(String address) {
        if (StringUtils.isBlank(address)) {
            return "";
        }
        return address.endsWith("/") ? address.substring(0, address.length() - 1) : address;
    }

    /**
     * Capture the current request context so it can be replayed on an async thread.
     */
    @Nullable
    public AsyncContext captureContext() {
        HttpServletRequest request = getCurrentRequest();
        if (request != null) {
            return new AsyncContext(
                    request.getScheme(),
                    request.getServerName(),
                    request.getServerPort()
            );
        }
        return null;
    }

    public void setAsyncContext(AsyncContext context) {
        asyncContext.set(context);
    }

    public void clearAsyncContext() {
        asyncContext.remove();
    }

    /**
     * Snapshot of the request scheme/host/port for replay on a thread without a bound request.
     */
    public static class AsyncContext {
        final String scheme;
        final String host;
        final int port;

        public AsyncContext(String scheme, String host, int port) {
            this.scheme = scheme;
            this.host = host;
            this.port = port;
        }

        @Override
        public String toString() {
            return scheme + "://" + host + ":" + port;
        }
    }
}
