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

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Application-wide activation of Spring's {@code @Scheduled} support. This is the single switch that
 * turns on every {@code @Scheduled} method in the application: the market / news / macro / board /
 * fund collection schedulers, plus the agent's scheduled-task reconcile sweep. Without it Spring
 * silently ignores {@code @Scheduled} (the collectors had been dormant for exactly this reason).
 *
 * <p>The {@link org.springframework.scheduling.TaskScheduler} the scheduling infrastructure uses is
 * Spring Boot's auto-configured one; with {@code spring.threads.virtual.enabled=true} it runs on
 * virtual threads, so a scheduled fire that blocks (a collector's upstream call, an agent run) does
 * not starve a fixed scheduler pool. The agent's self-arming scheduler injects that same
 * {@code TaskScheduler} rather than defining its own.
 *
 * @author RollW
 */
@EnableScheduling
@Configuration
public class SchedulingConfiguration {
}
