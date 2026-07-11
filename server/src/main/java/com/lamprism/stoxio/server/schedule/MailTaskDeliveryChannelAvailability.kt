package com.lamprism.stoxio.server.schedule

import com.lamprism.stoxio.agent.schedule.DeliverySpec
import com.lamprism.stoxio.agent.schedule.TaskDeliveryChannelAvailability
import com.lamprism.stoxio.push.mail.MailConfigKeys
import org.springframework.boot.mail.autoconfigure.MailProperties
import org.springframework.context.annotation.Primary
import org.springframework.stereotype.Component

/**
 * Exposes SMTP configuration as a task-creation policy without coupling the scheduling API to push.
 *
 * @author RollW
 */
@Component
@Primary
class MailTaskDeliveryChannelAvailability(
    private val mailProperties: MailProperties,
) : TaskDeliveryChannelAvailability {
    override fun unavailableReason(channel: String): String? {
        if (channel != DeliverySpec.CHANNEL_EMAIL) {
            return null
        }
        if (!MailConfigKeys.isDisabled(mailProperties.host) && !MailConfigKeys.isDisabled(mailProperties.username)) {
            return null
        }
        return "Email delivery is unavailable because mail is not configured."
    }
}
