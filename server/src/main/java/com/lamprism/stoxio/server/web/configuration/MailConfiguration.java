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

import com.google.common.base.Strings;
import com.lamprism.stoxio.config.ConfigReader;
import com.lamprism.stoxio.push.mail.MailConfigKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.mail.autoconfigure.MailProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Properties;

/**
 * Bridges the self-built layered config ({@link MailConfigKeys}) onto Spring's {@link MailProperties}
 * and {@link JavaMailSenderImpl}, replacing Boot's property-driven auto-configuration so SMTP
 * settings can come from the database/TOML/env layers and be updated at runtime.
 *
 * @author RollW
 */
@Configuration
public class MailConfiguration {
    private static final Logger logger = LoggerFactory.getLogger(MailConfiguration.class);

    private final ConfigReader configReader;
    private final MailConfigKeys mailConfigKeys;

    public MailConfiguration(ConfigReader configReader, MailConfigKeys mailConfigKeys) {
        this.configReader = configReader;
        this.mailConfigKeys = mailConfigKeys;
    }

    @Bean
    @Primary
    public MailProperties mailProperties() {
        MailProperties properties = new MailProperties();
        properties.setDefaultEncoding(StandardCharsets.UTF_8);
        setProperties(properties, configReader, mailConfigKeys);
        return properties;
    }

    @Bean
    @Primary
    public JavaMailSenderImpl javaMailSender(MailProperties mailProperties) {
        JavaMailSenderImpl javaMailSender = new JavaMailSenderImpl();
        applyProperties(mailProperties, javaMailSender);
        return javaMailSender;
    }

    public static void setProperties(MailProperties properties, ConfigReader configReader,
                                     MailConfigKeys keys) {
        Map<String, String> conf = properties.getProperties();
        conf.put("mail.smtp.auth", "true");
        conf.put("mail.smtp.starttls.enable", "false");
        conf.put("mail.smtp.starttls.required", "false");
        Boolean sslEnable = configReader.get(keys.getSmtpSslEnable());
        conf.put("mail.smtp.ssl.enable", String.valueOf(sslEnable));

        String host = configReader.get(keys.getSmtpHost());
        Integer port = configReader.get(keys.getSmtpPort());
        String username = configReader.get(keys.getUsername());
        String password = configReader.get(keys.getPassword());
        properties.setHost(host);
        properties.setPort(port);
        properties.setUsername(chooseSender(username, configReader, keys));
        properties.setPassword(password);
    }

    protected static void applyProperties(MailProperties properties, JavaMailSenderImpl sender) {
        logger.debug("Configure java mail sender, host: {}, port: {}", properties.getHost(), properties.getPort());
        sender.setHost(properties.getHost());
        if (properties.getPort() != null) {
            sender.setPort(properties.getPort());
        }
        sender.setUsername(properties.getUsername());
        sender.setPassword(properties.getPassword());
        sender.setProtocol(properties.getProtocol());
        if (properties.getDefaultEncoding() != null) {
            sender.setDefaultEncoding(properties.getDefaultEncoding().name());
        }
        if (!properties.getProperties().isEmpty()) {
            sender.setJavaMailProperties(asProperties(properties.getProperties()));
        }
    }

    private static Properties asProperties(Map<String, String> source) {
        Properties properties = new Properties();
        properties.putAll(source);
        return properties;
    }

    private static String chooseSender(String username, ConfigReader configReader,
                                       MailConfigKeys keys) {
        String sender = configReader.get(keys.getSenderName());
        if (Strings.isNullOrEmpty(sender)) {
            return username;
        }
        return sender + " <" + username + ">";
    }
}
