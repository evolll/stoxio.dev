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

import com.lamprism.stoxio.config.ConfigReader;
import com.lamprism.stoxio.config.ConfigSpecification;
import com.lamprism.stoxio.config.event.ConfigValueChangedEvent;
import com.lamprism.stoxio.push.mail.MailConfigKeys;
import org.springframework.boot.mail.autoconfigure.MailProperties;
import org.springframework.context.ApplicationListener;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;
import space.lingu.NonNull;

import static com.lamprism.stoxio.server.web.configuration.MailConfiguration.applyProperties;
import static com.lamprism.stoxio.server.web.configuration.MailConfiguration.setProperties;

/**
 * Re-applies SMTP settings onto the live {@link JavaMailSenderImpl} whenever a {@code mail.*} config
 * value changes, so a runtime update through the config system takes effect without a restart.
 *
 * @author RollW
 */
@Component
public class MailSettingListener implements ApplicationListener<ConfigValueChangedEvent<?, ?>> {
    private final MailProperties properties;
    private final JavaMailSenderImpl sender;
    private final ConfigReader configReader;
    private final MailConfigKeys mailConfigKeys;

    public MailSettingListener(MailProperties properties,
                               JavaMailSenderImpl sender,
                               ConfigReader configReader,
                               MailConfigKeys mailConfigKeys) {
        this.properties = properties;
        this.sender = sender;
        this.configReader = configReader;
        this.mailConfigKeys = mailConfigKeys;
    }

    private void reload() {
        setProperties(properties, configReader, mailConfigKeys);
        applyProperties(properties, sender);
    }

    @Override
    public void onApplicationEvent(@NonNull ConfigValueChangedEvent<?, ?> event) {
        ConfigSpecification<?, ?> specification = event.getSpecification();
        if (specification.getKey().getName().startsWith(MailConfigKeys.PREFIX)) {
            reload();
        }
    }
}
