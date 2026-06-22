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

package com.lamprism.stoxio.server.web.controller.resource;

import com.lamprism.stoxio.web.ExternalEndpointProvider;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;

/**
 * Serves the packaged Vue frontend and its runtime configuration.
 *
 * @author RollW
 */
@Controller
public class FrontendResourceController {
    private static final String ASSETS_PATH = "assets/";
    private static final String INDEX_HTML = "index.html";
    private static final String CONFIG_JS = "config.js";
    private static final String API_BASE_PATH = "/api/v1";

    private final Resource index = new ClassPathResource(ASSETS_PATH + INDEX_HTML);
    private final ExternalEndpointProvider externalEndpointProvider;

    public FrontendResourceController(ExternalEndpointProvider externalEndpointProvider) {
        this.externalEndpointProvider = externalEndpointProvider;
    }

    @GetMapping({"/", "/{*path}"})
    public void serveFrontendResource(
            HttpServletResponse response,
            @PathVariable(name = "path", required = false) String path
    ) throws IOException {
        String normalizedPath = normalizePath(path);
        if (isApiPath(normalizedPath) || !isSafePath(normalizedPath)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        if (CONFIG_JS.equals(normalizedPath)) {
            writeConfig(response);
            return;
        }

        Resource resource = normalizedPath.isEmpty() ? index : new ClassPathResource(ASSETS_PATH + normalizedPath);
        if (!resource.exists() || !resource.isReadable()) {
            if (hasFileExtension(normalizedPath)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            }
            writeIndex(response);
            return;
        }

        writeResource(response, resource, normalizedPath);
    }

    private String normalizePath(String path) {
        if (path == null || path.isBlank()) {
            return "";
        }
        String normalized = path;
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        return normalized;
    }

    private boolean isApiPath(String path) {
        return "api".equals(path) || path.startsWith("api/");
    }

    private boolean isSafePath(String path) {
        return !path.contains("..") && !path.contains("\\");
    }

    private boolean hasFileExtension(String path) {
        int lastSlash = path.lastIndexOf('/');
        int lastDot = path.lastIndexOf('.');
        return lastDot > lastSlash && lastDot < path.length() - 1;
    }

    private void writeConfig(HttpServletResponse response) throws IOException {
        String config = "window.config={" +
                "apiBaseUrl:" + quote(buildApiBaseUrl()) +
                ",webBaseUrl:" + quote(stripTrailingSlash(externalEndpointProvider.getExternalWebEndpoint())) +
                "};";

        response.setContentType("application/javascript");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.noStore().getHeaderValue());
        response.getOutputStream().write(config.getBytes(StandardCharsets.UTF_8));
    }

    private String buildApiBaseUrl() {
        String endpoint = stripTrailingSlash(externalEndpointProvider.getExternalApiEndpoint());
        if (endpoint.isEmpty()) {
            return API_BASE_PATH;
        }
        if (endpoint.endsWith(API_BASE_PATH)) {
            return endpoint;
        }
        return endpoint + API_BASE_PATH;
    }

    private String stripTrailingSlash(String value) {
        if (value == null) {
            return "";
        }
        String stripped = value.trim();
        while (stripped.endsWith("/")) {
            stripped = stripped.substring(0, stripped.length() - 1);
        }
        return stripped;
    }

    private String quote(String value) {
        StringBuilder builder = new StringBuilder(value.length() + 2);
        builder.append('"');
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            switch (character) {
                case '\\' -> builder.append("\\\\");
                case '"' -> builder.append("\\\"");
                case '\n' -> builder.append("\\n");
                case '\r' -> builder.append("\\r");
                case '<' -> builder.append("\\u003c");
                default -> builder.append(character);
            }
        }
        builder.append('"');
        return builder.toString();
    }

    private void writeIndex(HttpServletResponse response) throws IOException {
        if (!index.exists() || !index.isReadable()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        response.setContentType(MediaType.TEXT_HTML_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.noCache().getHeaderValue());
        index.getInputStream().transferTo(response.getOutputStream());
    }

    private void writeResource(HttpServletResponse response, Resource resource, String path) throws IOException {
        setContentType(response, path);
        response.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.maxAge(Duration.ofDays(30)).cachePublic().getHeaderValue());
        response.setHeader(HttpHeaders.VARY, "Accept-Encoding");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setContentLengthLong(resource.contentLength());
        resource.getInputStream().transferTo(response.getOutputStream());
    }

    private void setContentType(HttpServletResponse response, String path) {
        MediaType mediaType = MediaTypeFactory.getMediaType(path)
                .orElseGet(() -> fallbackMediaType(path));
        response.setContentType(mediaType.toString());
    }

    private MediaType fallbackMediaType(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".svg")) {
            return MediaType.valueOf("image/svg+xml");
        }
        if (lower.endsWith(".png")) {
            return MediaType.IMAGE_PNG;
        }
        if (lower.endsWith(".js") || lower.endsWith(".mjs")) {
            return MediaType.valueOf("application/javascript");
        }
        if (lower.endsWith(".css")) {
            return MediaType.valueOf("text/css");
        }
        if (lower.endsWith(".json") || lower.endsWith(".webmanifest")) {
            return MediaType.APPLICATION_JSON;
        }
        if (lower.endsWith(".ico")) {
            return MediaType.valueOf("image/x-icon");
        }
        if (lower.endsWith(".woff2")) {
            return MediaType.valueOf("font/woff2");
        }
        return MediaType.APPLICATION_OCTET_STREAM;
    }
}
