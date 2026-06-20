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

package com.lamprism.stoxio.push.mail

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import org.springframework.stereotype.Component

/**
 * SMTP configuration the push module contributes to the aggregated config system. Mail is
 * considered disabled until [SMTP_HOST] and [USERNAME] are set to real values (see [isDisabled]).
 *
 * @author RollW
 */
@Component
class MailConfigKeys : ConfigSpecificationSupplier {

    val smtpHost: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString(SMTP_HOST))
            .defaultValue(DISABLED)
            .description("SMTP server host, for example 'smtp.example.com'. Leave as 'disable' to turn mail off.")
            .build()

    val smtpPort: AttributedConfigSpecification<Int, String> =
        ConfigSpecificationBuilder(ConfigKey.ofInt(SMTP_PORT))
            .defaultValue(25)
            .description("SMTP server port, an integer between 0 and 65535. Defaults to 25.")
            .build()

    val smtpSslEnable: AttributedConfigSpecification<Boolean, String> =
        ConfigSpecificationBuilder(ConfigKey.ofBoolean(SMTP_SSL_ENABLE))
            .defaultValue(false)
            .description("Whether to establish an SSL connection with the SMTP server.")
            .build()

    val username: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString(USERNAME))
            .defaultValue(DISABLED)
            .description("Login user of the SMTP server. Leave as 'disable' to turn mail off.")
            .build()

    val password: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString(PASSWORD))
            .description("Login password of the SMTP server.")
            .secret()
            .build()

    val senderName: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString(SENDER_NAME))
            .defaultValue("Stoxio")
            .description("Display name placed on the From header of outgoing mail.")
            .build()

    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = listOf(smtpHost, smtpPort, smtpSslEnable, username, password, senderName)

    companion object {
        const val PREFIX = "mail."
        const val SMTP_HOST = "mail.smtp.host"
        const val SMTP_PORT = "mail.smtp.port"
        const val SMTP_SSL_ENABLE = "mail.smtp.ssl.enable"
        const val USERNAME = "mail.username"
        const val PASSWORD = "mail.password"
        const val SENDER_NAME = "mail.nickname"

        /**
         * Sentinel value that disables the mail channel when used as host or username.
         */
        const val DISABLED = "disable"

        @JvmStatic
        fun isDisabled(value: String?): Boolean {
            return value == null || value == DISABLED
        }
    }
}
