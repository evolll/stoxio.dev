package com.lamprism.stoxio.push.mail;

import com.lamprism.stoxio.push.MessageMimeType;
import com.lamprism.stoxio.push.SimplePushMessageBody;
import com.lamprism.stoxio.user.UserIdentity;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MailPushMessageStrategyTest {

    @Test
    void consumesQuotaForEveryRecipientBeforeSending() {
        JavaMailSender mailSender = mailSender();
        MailDeliveryQuota quota = mock(MailDeliveryQuota.class);
        MailPushMessageStrategy strategy = new MailPushMessageStrategy(mailSender, quota);

        strategy.push(
                new MailPushUser("sender@example.com", "Stoxio"),
                List.of(user("first@example.com"), user("second@example.com")),
                new SimplePushMessageBody("Subject", "Body", MessageMimeType.PLAIN_TEXT)
        );

        verify(quota).consume(2);
        verify(mailSender).send(any(MimeMessage.class));
    }

    @Test
    void doesNotSendWhenQuotaIsExhausted() {
        JavaMailSender mailSender = mailSender();
        MailDeliveryQuota quota = mock(MailDeliveryQuota.class);
        doThrow(new MailQuotaExceededException(2, 2, 1)).when(quota).consume(1);
        MailPushMessageStrategy strategy = new MailPushMessageStrategy(mailSender, quota);

        assertThrows(
                MailQuotaExceededException.class,
                () -> strategy.push(
                        new MailPushUser("sender@example.com", "Stoxio"),
                        user("target@example.com"),
                        new SimplePushMessageBody("Subject", "Body", MessageMimeType.PLAIN_TEXT)
                )
        );

        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    private JavaMailSender mailSender() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(message);
        return mailSender;
    }

    private UserIdentity user(String email) {
        UserIdentity user = mock(UserIdentity.class);
        when(user.getEmail()).thenReturn(email);
        return user;
    }
}
