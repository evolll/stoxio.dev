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

package com.lamprism.stoxio.security.authentication.registration.service;

import com.google.common.base.Strings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
// TODO: push module not yet available in stoxio
// import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.context.ApplicationListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import space.lingu.NonNull;
// TODO: push module not yet available in stoxio
// import com.lamprism.stoxio.push.HtmlMessageBuilder;
// import com.lamprism.stoxio.push.PushMessageBody;
// import com.lamprism.stoxio.push.PushMessageStrategy;
// import com.lamprism.stoxio.push.PushMessageStrategyProvider;
// import com.lamprism.stoxio.push.PushType;
// import com.lamprism.stoxio.push.mail.MailConfigKeys;
// import com.lamprism.stoxio.push.mail.MailPushUser;
import com.lamprism.stoxio.security.authentication.VerifiableToken;
import com.lamprism.stoxio.security.authentication.registration.OnUserRegistrationEvent;
import com.lamprism.stoxio.security.authentication.registration.RegisterTokenProvider;
import com.lamprism.stoxio.user.AttributedUser;
import com.lamprism.stoxio.web.ExternalEndpointProvider;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * @author RollW
 */
@Component
public class OnUserRegistrationEventListener implements ApplicationListener<OnUserRegistrationEvent> {
    private static final Logger logger = LoggerFactory.getLogger(OnUserRegistrationEventListener.class);

    private final RegisterTokenProvider registerTokenProvider;
    // TODO: push module not yet available in stoxio
    // private final PushMessageStrategyProvider pushMessageStrategyProvider;
    // private final MailProperties mailProperties;
    private final ExternalEndpointProvider externalEndpointProvider;

    private final String activationUrl;

    public OnUserRegistrationEventListener(RegisterTokenProvider registerTokenProvider,
                                           // TODO: push module not yet available in stoxio
                                           // MailProperties mailProperties,
                                           // PushMessageStrategyProvider pushMessageStrategyProvider,
                                           ExternalEndpointProvider externalEndpointProvider) {
        // TODO: push module not yet available in stoxio
        // this.pushMessageStrategyProvider = pushMessageStrategyProvider;
        this.registerTokenProvider = registerTokenProvider;
        // this.mailProperties = mailProperties;
        this.externalEndpointProvider = externalEndpointProvider;
        try {
            this.activationUrl = loadActivationUrl();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load activation URL", e);
        }
    }

    private String loadActivationUrl() throws IOException {
        // TODO: push module not yet available in stoxio - return placeholder
        Properties urlProps = new Properties();
        try (InputStream resourceAsStream = OnUserRegistrationEventListener.class.getResourceAsStream("url.properties")) {
            if (resourceAsStream == null) {
                return externalEndpointProvider.getExternalWebEndpoint() + "/activate";
            }
            urlProps.load(resourceAsStream);
        }
        String property = urlProps.getProperty("activation.url");
        if (Strings.isNullOrEmpty(property)) {
            return externalEndpointProvider.getExternalWebEndpoint() + "/activate";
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
        // TODO: push module not yet available in stoxio
        // if (mailProperties == null || Strings.isNullOrEmpty(mailProperties.getHost())) {
        //     logger.debug("Not configure the mail, skip sending mail.");
        //     return;
        // }
        // if (MailConfigKeys.isDisabled(mailProperties.getUsername())) {
        //     logger.debug("Mail is disabled, skip sending mail.");
        //     return;
        // }
        VerifiableToken registerToken = registerTokenProvider.createRegisterToken(user);
        String activationUrl = this.activationUrl.replace("{token}", registerToken.token());

        String confirmUrl = externalEndpointProvider.getExternalWebEndpoint() + activationUrl;
        // TODO: push module not yet available in stoxio
        // // TODO: read email template
        // PushMessageBody messageBody = new HtmlMessageBuilder()
        //         .setTitle("[Stoxio] Registration Confirmation")
        //         .appendParagraph("Dear " + user.getUsername() + ",")
        //         .breakLine()
        //         .appendParagraph("You are now registering a new account, click the link below to confirm activate.")
        //         .breakLine().breakLine()
        //         .appendLink(confirmUrl, "Confirm Activate")
        //         .breakLine().breakLine()
        //         .appendParagraph("If you are not registering for this account, please ignore this message.")
        //         .breakLine()
        //         .appendParagraph("Sincerely, Stoxio Team.")
        //         .build();
        // PushMessageStrategy emailStrategy =
        //         pushMessageStrategyProvider.getPushMessageStrategy(PushType.EMAIL);
        // emailStrategy.push(
        //         new MailPushUser(mailProperties.getUsername(), null),
        //         user,
        //         messageBody
        // );
    }
}
