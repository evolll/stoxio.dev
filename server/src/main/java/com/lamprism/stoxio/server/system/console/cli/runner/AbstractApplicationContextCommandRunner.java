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

package com.lamprism.stoxio.server.system.console.cli.runner;

import com.lamprism.stoxio.server.StoxioApplication;
import com.lamprism.stoxio.server.system.console.CommandSpecification;
import com.lamprism.stoxio.server.system.console.SimpleCommandSpecification;
import com.lamprism.stoxio.server.system.console.cli.CommandRunContext;
import com.lamprism.stoxio.server.system.console.cli.CommandRunner;
import com.lamprism.stoxio.server.system.console.cli.CommonOptions;
import com.lamprism.stoxio.server.web.BannerPrintListener;
import com.lamprism.stoxio.server.web.LoggingPostApplicationPreparedEventListener;
import com.lamprism.stoxio.server.web.StoxioEnvKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.event.ApplicationStartedEvent;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationListener;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.StandardEnvironment;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Abstract base class for command runners that require Spring application context.
 *
 * @author RollW
 */
public abstract class AbstractApplicationContextCommandRunner implements CommandRunner {

    @Override
    public final int runCommand(CommandRunContext context) {
        Map<String, Object> overrideProperties = new HashMap<>();
        overrideProperties.put("spring.application.name", "Stoxio");
        String configPath = Objects.requireNonNullElse(context.getArguments().get("--config"), "")
                .toString();
        overrideProperties.put(StoxioEnvKeys.RAW_ARGS, context.getRawArgs());
        overrideProperties.put(StoxioEnvKeys.CONFIG_PATH, configPath);
        setupFixedProperties(overrideProperties);
        onProcessProperties(overrideProperties);
        startApplication(new String[0], determineWebApplicationType(),
                new CommandTask(context, getType()), overrideProperties);
        return 0;
    }

    private void startApplication(String[] args,
                                  WebApplicationType webApplication,
                                  CommandTask onApplicationPrepared,
                                  Map<String, Object> additionalProperties) {
        ConfigurableEnvironment environment = new StandardEnvironment();
        SpringApplicationBuilder builder = new SpringApplicationBuilder(StoxioApplication.class)
                .environment(environment)
                .bannerMode(Banner.Mode.OFF)
                .properties(additionalProperties)
                .web(webApplication)
                .listeners(
                        new LoggingPostApplicationPreparedEventListener(),
                        new BannerPrintListener(),
                        new ApplicationStartedListener(onApplicationPrepared));
        SpringApplication application = builder.build();
        application.run(args);
    }

    private WebApplicationType determineWebApplicationType() {
        return switch (getType()) {
            case SERVICE, SERVICE_EXIT -> WebApplicationType.SERVLET;
            case TASK, TASK_KEEP_ALIVE -> WebApplicationType.NONE;
        };
    }

    protected abstract int doRunCommand(CommandRunContext context, ApplicationContext applicationContext);

    public abstract Type getType();

    @Override
    public final CommandSpecification getCommandSpecification() {
        SimpleCommandSpecification.Builder builder = SimpleCommandSpecification.builder()
                .setGroup("Application Commands")
                .setOptions(List.of(CommonOptions.CONFIG));
        onConfigureCommandSpecification(builder);
        return builder.build();
    }

    protected void onProcessProperties(Map<String, Object> properties) {
    }

    protected void onConfigureCommandSpecification(SimpleCommandSpecification.Builder builder) {
    }

    private static void setupFixedProperties(Map<String, Object> properties) {
        properties.put("spring.web.resources.add-mappings", false);
        properties.put("spring.output.ansi.enabled", "always");
        properties.put("spring.jackson.mapper.ACCEPT_CASE_INSENSITIVE_ENUMS", true);
        properties.put("web-common.context-initialize-filter", true);
        properties.put("spring.config.location", "");
        properties.put("spring.messages.basename", "messages");
        properties.put("spring.jmx.enabled", false);
        properties.put("spring.jpa.properties.hibernate.globally_quoted_identifiers", "true");
        properties.put("spring.jpa.properties.hibernate.timezone.default_storage", "NORMALIZE_UTC");
        properties.put("spring.jpa.hibernate.ddl-auto", "none");
        properties.put("spring.jpa.open-in-view", false);
        properties.put("spring.threads.virtual.enabled", true);

        // Disable all actuator endpoints
        properties.put("management.endpoints.web.exposure.exclude", "*");
        properties.put("management.endpoints.jmx.exposure.exclude", "*");
    }

    public enum Type {
        SERVICE,
        SERVICE_EXIT,
        TASK,
        TASK_KEEP_ALIVE;

        public boolean exitsAfterRun() {
            return this == SERVICE_EXIT || this == TASK;
        }
    }

    private class CommandTask {
        private final CommandRunContext context;
        private final Type type;

        public CommandTask(CommandRunContext context, Type type) {
            this.context = context;
            this.type = type;
        }

        public int execute(ApplicationContext applicationContext) {
            try {
                return doRunCommand(context, applicationContext);
            } catch (Exception e) {
                Logger logger = LoggerFactory.getLogger(StoxioApplication.class);
                logger.error("Error occurred while running command: {}", context.getRawArgs(), e);
                return -1;
            }
        }

        public Type getType() {
            return type;
        }
    }

    private static class ApplicationStartedListener implements ApplicationListener<ApplicationStartedEvent> {
        private static final Logger logger = LoggerFactory.getLogger(ApplicationStartedListener.class);

        private final CommandTask task;

        public ApplicationStartedListener(CommandTask task) {
            this.task = task;
        }

        @Override
        public void onApplicationEvent(ApplicationStartedEvent event) {
            ConfigurableApplicationContext applicationContext = event.getApplicationContext();
            try {
                int code = task.execute(applicationContext);
                if (task.getType().exitsAfterRun()) {
                    logger.debug("Application will exit after running command since the command type is {}.",
                            task.getType());
                    applicationContext.close();
                    System.exit(code);
                    return;
                }
                logger.debug("Command executed for {} with exit code: {}, application will keep running.",
                        task.getType(), code);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }
    }
}
