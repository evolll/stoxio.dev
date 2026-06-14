/*
 * Copyright (C) 2023-2025 RollW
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

import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.aop.interceptor.SimpleAsyncUncaughtExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.VirtualThreadTaskExecutor;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;

import java.util.concurrent.Executor;

/**
 * @author RollW
 */
@EnableAsync(proxyTargetClass = true)
@Configuration
public class AsyncConfiguration implements AsyncConfigurer {

    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return new SimpleAsyncUncaughtExceptionHandler();
    }

    @Override
    public Executor getAsyncExecutor() {
        return mainScheduledExecutorService();
    }

    /**
     * Backs {@code @Async} (and the captcha unblocker, which injects this by name) with a
     * virtual-thread-per-task executor. The work here is IO-bound and bursty (captcha solve, P/L
     * backfill, registration side effects); virtual threads make a blocked task nearly free instead of
     * pinning a pooled platform thread, and there is no fixed pool size or queue to overflow. This
     * keeps the whole application on virtual threads alongside {@code spring.threads.virtual.enabled},
     * which only covers Spring-managed executors (Tomcat, the scheduler) and not this manual bean.
     */
    @Bean
    public Executor mainScheduledExecutorService() {
        return new VirtualThreadTaskExecutor("async-main-");
    }
}
