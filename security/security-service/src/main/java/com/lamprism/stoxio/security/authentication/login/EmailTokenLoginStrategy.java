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

package com.lamprism.stoxio.security.authentication.login;

import com.google.common.io.ByteStreams;
import com.lamprism.stoxio.push.MailTemplateRenderer;
import com.lamprism.stoxio.push.MessageMimeType;
import com.lamprism.stoxio.push.PushMessageStrategy;
import com.lamprism.stoxio.push.PushMessageStrategyProvider;
import com.lamprism.stoxio.push.PushType;
import com.lamprism.stoxio.push.SimplePushMessageBody;
import com.lamprism.stoxio.push.mail.MailConfigKeys;
import com.lamprism.stoxio.push.mail.MailPushUser;
import com.lamprism.stoxio.user.AttributedUserDetails;
import com.lamprism.stoxio.web.ExternalEndpointProvider;
import org.apache.commons.lang3.RandomStringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.mail.autoconfigure.MailProperties;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import space.lingu.NonNull;
import space.lingu.Nullable;
import tech.rollw.common.web.AuthErrorCode;
import tech.rollw.common.web.ErrorCode;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

/**
 * 5-character random alphanumeric string, non case-sensitive.
 *
 * @author RollW
 */
@Component
public class EmailTokenLoginStrategy implements LoginStrategy {
    private static final Logger logger = LoggerFactory.getLogger(EmailTokenLoginStrategy.class);

    private static final String CACHE = "login-email-token";
    private static final String BODY_BASE = "email_templates/email-login-code";
    private static final String SITE_NAME = "Stoxio";

    private final Cache cache;
    private final MailProperties mailProperties;
    private final PushMessageStrategyProvider pushMessageStrategyProvider;
    private final ExternalEndpointProvider externalEndpointProvider;

    public EmailTokenLoginStrategy(CacheManager cacheManager,
                                    MailProperties mailProperties,
                                    PushMessageStrategyProvider pushMessageStrategyProvider,
                                    ExternalEndpointProvider externalEndpointProvider) {
        this.cache = cacheManager.getCache(CACHE);
        this.mailProperties = mailProperties;
        this.pushMessageStrategyProvider = pushMessageStrategyProvider;
        this.externalEndpointProvider = externalEndpointProvider;
    }

    private static final String FULL_SEQUENCE = "ABCDEFGHIJKLMNOPQRSTUVWXYZ1234567890";

    @Override
    public LoginVerifiableToken createToken(AttributedUserDetails user) throws LoginTokenException {
        String token = RandomStringUtils.secure().next(5, FULL_SEQUENCE);
        long expireTime = System.currentTimeMillis() + 1000 * 5 * 60;
        // save to cache if it already has a token in it
        LoginConfirmToken oldToken =
                cache.get(user.getUserId(), LoginConfirmToken.class);
        if (oldToken != null) {
            throw new LoginTokenException(AuthErrorCode.ERROR_TOKEN_NOT_EXPIRED);
        }
        LoginConfirmToken confirmToken =
                LoginConfirmToken.emailToken(token, user.getUserId(), expireTime);
        cache.put(user.getUserId(), confirmToken);
        return confirmToken;
    }

    @NonNull
    @Override
    public ErrorCode verify(String token, @NonNull AttributedUserDetails user) {
        if (token == null) {
            return AuthErrorCode.ERROR_INVALID_TOKEN;
        }
        LoginConfirmToken confirmToken =
                cache.get(user.getUserId(), LoginConfirmToken.class);
        if (confirmToken == null) {
            return AuthErrorCode.ERROR_TOKEN_NOT_EXIST;
        }
        if (token.equalsIgnoreCase(confirmToken.token())) {
            cache.evictIfPresent(user.getUserId());
            return AuthErrorCode.SUCCESS;
        }
        return AuthErrorCode.ERROR_TOKEN_NOT_MATCH;
    }

    @Override
    public void sendToken(LoginVerifiableToken token, AttributedUserDetails user,
                          @Nullable Options requestInfo) throws LoginTokenException, IOException {
        if (!(token instanceof LoginConfirmToken confirmToken)) {
            throw new LoginTokenException(AuthErrorCode.ERROR_INVALID_TOKEN);
        }
        if (MailConfigKeys.isDisabled(mailProperties.getHost())) {
            logger.debug("Mail is disabled, skip sending login token to {}.", user.getUsername());
            return;
        }
        try {
            Locale locale = requestInfo != null ? requestInfo.getLocale() : null;
            String text = getMailText(confirmToken.token(), user, locale);
            String subject = getSubject(user, locale);
            PushMessageStrategy pushMessageStrategy =
                    pushMessageStrategyProvider.getPushMessageStrategy(PushType.EMAIL);
            pushMessageStrategy.push(
                    new MailPushUser(
                            mailProperties.getUsername(),
                            mailProperties.getProperties().get(MailConfigKeys.SENDER_NAME.getKey().getName())
                    ),
                    user,
                    new SimplePushMessageBody(subject, text, MessageMimeType.HTML)
            );
        } catch (FileNotFoundException e) {
            logger.error("Mail template not found", e);
            throw e;
        } catch (IOException e) {
            logger.error("Failed to read mail template", e);
            throw e;
        }
    }

    @Override
    public LoginStrategyType getStrategyType() {
        return LoginStrategyType.EMAIL_TOKEN;
    }

    private Map<String, String> tokens(String token, AttributedUserDetails user) {
        return Map.of(
                "SITE_NAME", SITE_NAME,
                "USERNAME", user.getUsername(),
                "CODE", token,
                "LOGO_URL", logoUrl(),
                "CONTACT", mailProperties.getUsername()
        );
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

    private String getMailText(String token, AttributedUserDetails user, Locale locale) throws IOException {
        String text = read(localizedPath(BODY_BASE, ".html_template", locale), BODY_BASE + ".html_template");
        return MailTemplateRenderer.render(text, tokens(token, user));
    }

    private String getSubject(AttributedUserDetails user, Locale locale) {
        String subjectTemplate = readOptional(localizedPath(BODY_BASE, ".subject", locale));
        if (subjectTemplate == null) {
            subjectTemplate = readOptional(BODY_BASE + ".subject");
        }
        if (subjectTemplate == null) {
            return "[" + SITE_NAME + "] Login token confirmation";
        }
        return MailTemplateRenderer.render(subjectTemplate, tokens("", user));
    }

    private String read(String resourcePath, String fallbackPath) throws IOException {
        ClassPathResource resource = new ClassPathResource(resourcePath);
        if (resource.exists()) {
            byte[] data = ByteStreams.toByteArray(resource.getInputStream());
            return new String(data, StandardCharsets.UTF_8);
        }
        resource = new ClassPathResource(fallbackPath);
        if (!resource.exists()) {
            throw new FileNotFoundException("Default resource not found: " + fallbackPath);
        }
        byte[] data = ByteStreams.toByteArray(resource.getInputStream());
        return new String(data, StandardCharsets.UTF_8);
    }

    @Nullable
    private String readOptional(String resourcePath) {
        ClassPathResource resource = new ClassPathResource(resourcePath);
        if (!resource.exists()) {
            return null;
        }
        try {
            byte[] data = ByteStreams.toByteArray(resource.getInputStream());
            return new String(data, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    private String localizedPath(String base, String suffix, Locale locale) {
        if (locale == null) {
            return base + suffix;
        }
        return base + suffix + "_" + locale.toLanguageTag();
    }
}
