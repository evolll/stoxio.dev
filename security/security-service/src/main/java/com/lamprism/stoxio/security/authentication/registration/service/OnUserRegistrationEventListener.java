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

package com.lamprism.stoxio.security.authentication.registration.service;

import com.google.common.base.Strings;
import com.google.common.io.ByteStreams;
import com.lamprism.stoxio.push.HtmlMessageBuilder;
import com.lamprism.stoxio.push.MailTemplateRenderer;
import com.lamprism.stoxio.push.MessageMimeType;
import com.lamprism.stoxio.push.PushMessageBody;
import com.lamprism.stoxio.push.PushMessageStrategy;
import com.lamprism.stoxio.push.PushMessageStrategyProvider;
import com.lamprism.stoxio.push.PushType;
import com.lamprism.stoxio.push.SimplePushMessageBody;
import com.lamprism.stoxio.push.mail.MailConfigKeys;
import com.lamprism.stoxio.push.mail.MailPushUser;
import com.lamprism.stoxio.security.authentication.VerifiableToken;
import com.lamprism.stoxio.security.authentication.registration.OnUserRegistrationEvent;
import com.lamprism.stoxio.security.authentication.registration.RegisterTokenProvider;
import com.lamprism.stoxio.user.AttributedUser;
import com.lamprism.stoxio.web.ExternalEndpointProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.mail.autoconfigure.MailProperties;
import org.springframework.context.ApplicationListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import space.lingu.NonNull;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Listens for a new registration and, when email verification is needed, mints an activation token
 * and mails the activation link. Runs asynchronously so registration does not block on SMTP.
 *
 * @author RollW
 */
@Component
public class OnUserRegistrationEventListener implements ApplicationListener<OnUserRegistrationEvent> {
    private static final Logger logger = LoggerFactory.getLogger(OnUserRegistrationEventListener.class);

    private static final String DEFAULT_ACTIVATION_PATH = "/activate?token={token}";
    private static final String TEMPLATE_BASE = "email_templates/email-activation";
    private static final String SITE_NAME = "Stoxio";

    private final RegisterTokenProvider registerTokenProvider;
    private final PushMessageStrategyProvider pushMessageStrategyProvider;
    private final MailProperties mailProperties;
    private final ExternalEndpointProvider externalEndpointProvider;

    private final String activationPath;

    public OnUserRegistrationEventListener(RegisterTokenProvider registerTokenProvider,
                                           MailProperties mailProperties,
                                           PushMessageStrategyProvider pushMessageStrategyProvider,
                                           ExternalEndpointProvider externalEndpointProvider) {
        this.pushMessageStrategyProvider = pushMessageStrategyProvider;
        this.registerTokenProvider = registerTokenProvider;
        this.mailProperties = mailProperties;
        this.externalEndpointProvider = externalEndpointProvider;
        try {
            this.activationPath = loadActivationPath();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load activation path", e);
        }
    }

    private String loadActivationPath() throws IOException {
        Properties urlProps = new Properties();
        try (InputStream resourceAsStream = OnUserRegistrationEventListener.class.getResourceAsStream("url.properties")) {
            if (resourceAsStream == null) {
                return DEFAULT_ACTIVATION_PATH;
            }
            urlProps.load(resourceAsStream);
        }
        String property = urlProps.getProperty("activation.path");
        if (Strings.isNullOrEmpty(property)) {
            return DEFAULT_ACTIVATION_PATH;
        }
        return property;
    }

    @Override
    @Async
    public void onApplicationEvent(@NonNull OnUserRegistrationEvent event) {
        handleRegistration(event);
    }

    private void handleRegistration(@NonNull OnUserRegistrationEvent event) {
        AttributedUser user = event.getUser();
        if (user.isEnabled()) {
            logger.debug("User '{}' is already enabled, skip sending mail.", user.getUsername());
            return;
        }
        if (MailConfigKeys.isDisabled(mailProperties.getHost())) {
            // TODO: enable user directly
            logger.debug("Mail is disabled, skip sending activation mail to '{}'.", user.getUsername());
            return;
        }

        VerifiableToken registerToken = registerTokenProvider.createRegisterToken(user);
        String path = activationPath.replace("{token}", registerToken.token());
        String confirmUrl = externalEndpointProvider.getExternalWebEndpoint() + path;

        PushMessageBody messageBody = buildMessageBody(user, confirmUrl, event.getLocale());
        PushMessageStrategy emailStrategy =
                pushMessageStrategyProvider.getPushMessageStrategy(PushType.EMAIL);
        emailStrategy.push(
                new MailPushUser(
                        mailProperties.getUsername(),
                        mailProperties.getProperties().get(MailConfigKeys.SENDER_NAME.getKey().getName())
                ),
                user,
                messageBody
        );
    }

    private PushMessageBody buildMessageBody(AttributedUser user, String confirmUrl, Locale locale) {
        String template = readLocalized(TEMPLATE_BASE + ".html_template", locale);
        if (template != null) {
            Map<String, String> tokens = Map.of(
                    "SITE_NAME", SITE_NAME,
                    "USERNAME", user.getUsername(),
                    "ACTIVATION_URL", confirmUrl,
                    "LOGO_URL", logoUrl(),
                    "CONTACT", mailProperties.getUsername()
            );
            String content = MailTemplateRenderer.render(template, tokens);
            String subjectTemplate = readLocalized(TEMPLATE_BASE + ".subject", locale);
            String subject = subjectTemplate != null
                    ? MailTemplateRenderer.render(subjectTemplate, tokens)
                    : "[" + SITE_NAME + "] Registration Confirmation";
            return new SimplePushMessageBody(subject, content, MessageMimeType.HTML);
        }
        return new HtmlMessageBuilder()
                .setTitle("[" + SITE_NAME + "] Registration Confirmation")
                .appendParagraph("Dear " + user.getUsername() + ",")
                .breakLine()
                .appendParagraph("You are now registering a new account, click the link below to confirm activation.")
                .breakLine().breakLine()
                .appendLink(confirmUrl, "Confirm Activation")
                .breakLine().breakLine()
                .appendParagraph("If you are not registering for this account, please ignore this message.")
                .breakLine()
                .appendParagraph("Sincerely, Stoxio Team.")
                .build();
    }

    /**
     * Reads the locale-specific resource first ({@code <base>_<language-tag>}, e.g.
     * {@code email-activation.html_template_zh-Hans}), falling back to the default resource. The
     * language tag matches the frontend locale key and the per-locale template file suffix.
     */
    private String readLocalized(String base, Locale locale) {
        if (locale != null) {
            String content = readResource(base + "_" + locale.toLanguageTag());
            if (content != null) {
                return content;
            }
        }
        return readResource(base);
    }

    private String readResource(String path) {
        if (path == null) {
            return null;
        }
        ClassPathResource resource = new ClassPathResource(path);
        if (!resource.exists()) {
            return null;
        }
        try (InputStream stream = resource.getInputStream()) {
            return new String(ByteStreams.toByteArray(stream), StandardCharsets.UTF_8);
        } catch (IOException e) {
            logger.warn("Failed to read mail template '{}', falling back.", path, e);
            return null;
        }
    }

    private String logoUrl() {
        return stripTrailingSlash(externalEndpointProvider.getExternalWebEndpoint()) + "/logo.png";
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
}
