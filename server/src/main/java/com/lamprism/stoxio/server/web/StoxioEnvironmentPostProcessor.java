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

package com.lamprism.stoxio.server.web;

import com.lamprism.stoxio.config.ConfigProvider;
import com.lamprism.stoxio.config.ConfigReader;
import com.lamprism.stoxio.config.layered.CombinedConfigProvider;
import com.lamprism.stoxio.config.source.EnvironmentConfigReader;
import com.lamprism.stoxio.config.source.TomlConfigReader;
import com.lamprism.stoxio.server.logging.FileCommonStructuredLogFormatter;
import com.lamprism.stoxio.server.logging.JsonStructuredLogFormatter;
import com.lamprism.stoxio.server.logging.LoggingConfigKeys;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Spring {@link org.springframework.boot.EnvironmentPostProcessor} that loads TOML configuration
 * and creates a ConfigProvider for the application.
 *
 * @author RollW
 */
public class StoxioEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static final Logger logger = LoggerFactory.getLogger(StoxioEnvironmentPostProcessor.class);
    private static final String SETUP_PROPERTIES = "stoxioSetupProperties";
    private static final String LOCAL_CONFIG_LOADER = "stoxio.config.local-provider";
    private static final String CONFIG_FILE_ENV = "STOXIO_CONFIG_FILE";
    private static final String DEFAULT_CONFIG_FILE = "conf/stoxio.toml";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment,
                                       SpringApplication application) {
        String[] rawArgs = environment.getProperty(StoxioEnvKeys.RAW_ARGS, String[].class);
        String configPath = environment.getProperty(StoxioEnvKeys.CONFIG_PATH, String.class);
        logger.debug("Passed rawArgs: {}", Arrays.toString(rawArgs));

        if (rawArgs == null) {
            throw new IllegalStateException("Raw arguments not found.");
        }

        ConfigProvider localProvider = createLocalProvider(configPath);
        Map<String, Object> setupProperties = new HashMap<>();
        setPropertiesNeedsInStartup(setupProperties, localProvider);

        MutablePropertySources propertySources = environment.getPropertySources();
        propertySources.addFirst(new MapPropertySource(SETUP_PROPERTIES, setupProperties));
    }

    private void setPropertiesNeedsInStartup(Map<String, Object> properties, ConfigProvider localProvider) {
        properties.put("server.port", localProvider.get("server.port"));
        properties.put("spring.threads.virtual.enabled", true);
        properties.put(LOCAL_CONFIG_LOADER, localProvider);
        try {
            setupLoggingProperties(properties, localProvider);
        } catch (RuntimeException e) {
            throw new ServerInitializeException(new ServerInitializeException.Detail(
                    "Failed to setup logging configs, due to: " + e.getMessage(),
                    "Check the logging configs in your local config file."
            ), e);
        }
    }

    private void setupLoggingProperties(Map<String, Object> properties, ConfigProvider localProvider) {
        Set<String> loggingLevel = localProvider.get(LoggingConfigKeys.LOGGING_LEVEL);
        Map<String, String> loggingLevels = LoggingConfigKeys.parseLoggingLevel(loggingLevel);
        for (Map.Entry<String, String> entry : loggingLevels.entrySet()) {
            properties.put("logging.level." + entry.getKey(), entry.getValue());
        }

        String loggingFilePath = localProvider.get(LoggingConfigKeys.LOGGING_FILE_PATH);
        if (Objects.equals(loggingFilePath, LoggingConfigKeys.LOGGING_PATH_CONSOLE)) {
            logger.info("Set logging to console, no file logging.");
            return;
        }

        properties.put("logging.file.path", loggingFilePath);
        properties.put("logging.file.name", "${logging.file.path}/stoxio.log");
        properties.put("logging.logback.rollingpolicy.max-file-size",
                localProvider.get(LoggingConfigKeys.LOGGING_FILE_MAX_SIZE));
        properties.put("logging.logback.rollingpolicy.max-history",
                localProvider.get(LoggingConfigKeys.LOGGING_FILE_MAX_HISTORY));
        properties.put("logging.logback.rollingpolicy.total-size-cap",
                localProvider.get(LoggingConfigKeys.LOGGING_FILE_TOTAL_SIZE_CAP));
        properties.put("logging.logback.rollingpolicy.file-name-pattern",
                "${logging.file.path}/stoxio-%d{yyyy-MM-dd}.%i.log");

        String format = localProvider.get(LoggingConfigKeys.LOGGING_FILE_FORMAT);
        if (StringUtils.equalsIgnoreCase(format, LoggingConfigKeys.LOGGING_FORMAT_JSON)) {
            properties.put("logging.structured.format.file", JsonStructuredLogFormatter.class.getCanonicalName());
        } else if (StringUtils.equalsIgnoreCase(format, LoggingConfigKeys.LOGGING_FORMAT_TEXT)) {
            properties.put("logging.structured.format.file", FileCommonStructuredLogFormatter.class.getCanonicalName());
        } else {
            throw new ServerInitializeException(new ServerInitializeException.Detail(
                    "Invalid logging file format: " + format,
                    "Check the logging file format in your local config file."
            ));
        }
    }

    private ConfigProvider createLocalProvider(String path) {
        boolean allowFail = StringUtils.isBlank(path);
        try {
            InputStream inputStream = resolveConfigStream(path, allowFail);
            TomlConfigReader tomlReader = new TomlConfigReader(inputStream);
            EnvironmentConfigReader envReader = new EnvironmentConfigReader();

            List<ConfigReader> readers = List.of(envReader, tomlReader);
            return new CombinedConfigProvider(readers, List.of());
        } catch (FileNotFoundException e) {
            throw new RuntimeException(
                    "Failed to find local config file: " + e.getMessage() +
                            ". Check the file path of the local config file.", e
            );
        }
    }

    private InputStream resolveConfigStream(String path, boolean allowFail) throws FileNotFoundException {
        // 1. Try explicit path from --config argument
        if (StringUtils.isNotBlank(path)) {
            File configFile = new File(path);
            if (configFile.isFile()) {
                return new FileInputStream(configFile);
            }
            if (!allowFail) {
                throw new FileNotFoundException("Config file not found: " + path);
            }
        }

        // 2. Try environment variable
        String envPath = System.getenv(CONFIG_FILE_ENV);
        if (StringUtils.isNotBlank(envPath)) {
            File envFile = new File(envPath);
            if (envFile.isFile()) {
                return new FileInputStream(envFile);
            }
        }

        // 3. Try default config file
        File defaultFile = new File(DEFAULT_CONFIG_FILE);
        if (defaultFile.isFile()) {
            return new FileInputStream(defaultFile);
        }

        File currentPathFile = new File("stoxio.toml");
        if (currentPathFile.isFile()) {
            return new FileInputStream(currentPathFile);
        }

        InputStream classpathStream = getClass().getResourceAsStream("/stoxio.toml");
        if (classpathStream != null) {
            return classpathStream;
        }

        if (!allowFail) {
            throw new FileNotFoundException("No config file found. Tried: " + path +
                    ", " + CONFIG_FILE_ENV + "=" + envPath +
                    ", " + DEFAULT_CONFIG_FILE +
                    ", classpath:/stoxio.toml");
        }

        // Return empty stream if allowed to fail
        return InputStream.nullInputStream();
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }
}
