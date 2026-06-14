/*
 * Copyright (C) 2023 RollW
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

package com.lamprism.stoxio.server.web.configuration.filter;

import com.lamprism.stoxio.web.common.ApiContext;
import com.lamprism.stoxio.web.common.ApiContextAware;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tech.rollw.common.web.system.ContextThread;
import tech.rollw.common.web.system.ContextThreadAware;

import java.io.IOException;
import java.time.OffsetDateTime;

/**
 * @author RollW
 */
@Component
public class ApiContextInitializeFilter extends OncePerRequestFilter {
    private final ContextThreadAware<ApiContext> apiContextThreadAware;

    public ApiContextInitializeFilter(ContextThreadAware<ApiContext> apiContextThreadAware) {
        this.apiContextThreadAware = apiContextThreadAware;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        ContextThread<ApiContext> contextThread =
                apiContextThreadAware.assambleContextThread(null);
        ApiContext apiContext = createApiContext(request);
        contextThread.setContext(apiContext);
        try {
            filterChain.doFilter(request, response);
        } finally {
            contextThread.clearContext();
        }
    }

    private ApiContext createApiContext(HttpServletRequest request) {
        String requestUri = request.getRequestURI();
        HttpMethod method = HttpMethod.valueOf(request.getMethod());
        String ip = request.getRemoteAddr();
        OffsetDateTime timestamp = OffsetDateTime.now();
        return new ApiContext(
                ip,
                LocaleContextHolder.getLocale(),
                method, null, timestamp,
                requestUri
        );
    }
}
