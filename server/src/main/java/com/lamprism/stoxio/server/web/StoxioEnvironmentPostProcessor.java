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
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.EnvironmentPostProcessor;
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
        properties.put(LOCAL_CONFIG_LOADER, localProvider);
        setupLoggingProperties(properties, localProvider);
    }

    private void setupLoggingProperties(Map<String, Object> properties, ConfigProvider localProvider) {
        // Logging level
        String loggingLevel = localProvider.get("logging.level");
        if (StringUtils.isNotBlank(loggingLevel)) {
            // Format: "root=INFO,com.lamprism=DEBUG"
            String[] entries = loggingLevel.split(",");
            for (String entry : entries) {
                String[] parts = entry.split("=", 2);
                if (parts.length == 2) {
                    properties.put("logging.level." + parts[0].trim(), parts[1].trim());
                }
            }
        }

        // Logging file path
        String loggingFilePath = localProvider.get("logging.file.path");
        if (StringUtils.isNotBlank(loggingFilePath) && !"console".equalsIgnoreCase(loggingFilePath)) {
            properties.put("logging.file.path", loggingFilePath);
            properties.put("logging.file.name", "${logging.file.path}/stoxio.log");
            properties.put("logging.logback.rollingpolicy.max-file-size",
                    localProvider.get("logging.file.max-size"));
            properties.put("logging.logback.rollingpolicy.max-history",
                    localProvider.get("logging.file.max-history"));
            properties.put("logging.logback.rollingpolicy.total-size-cap",
                    localProvider.get("logging.file.total-size-cap"));
            properties.put("logging.logback.rollingpolicy.file-name-pattern",
                    "${logging.file.path}/stoxio-%d{yyyy-MM-dd}.%i.log");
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

        // 4. Try classpath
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
