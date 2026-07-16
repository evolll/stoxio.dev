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
object MailConfigKeys : ConfigSpecificationSupplier {

    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = SPECIFICATIONS

    const val PREFIX = "mail."

    /**
     * Sentinel value that disables the mail channel when used as host or username.
     */
    const val DISABLED = "disable"

    @JvmField
    val SMTP_HOST: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("mail.smtp.host"))
            .defaultValue(DISABLED)
            .description("SMTP server host, for example 'smtp.example.com'. Leave as 'disable' to turn mail off.")
            .build()

    @JvmField
    val SMTP_PORT: AttributedConfigSpecification<Int, String> =
        ConfigSpecificationBuilder(ConfigKey.ofInt("mail.smtp.port"))
            .defaultValue(25)
            .description("SMTP server port, an integer between 0 and 65535. Defaults to 25.")
            .build()

    @JvmField
    val SMTP_SSL_ENABLE: AttributedConfigSpecification<Boolean, String> =
        ConfigSpecificationBuilder(ConfigKey.ofBoolean("mail.smtp.ssl.enable"))
            .defaultValue(false)
            .description("Whether to establish an SSL connection with the SMTP server.")
            .build()

    @JvmField
    val USERNAME: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("mail.username"))
            .defaultValue(DISABLED)
            .description("Login user of the SMTP server. Leave as 'disable' to turn mail off.")
            .build()

    @JvmField
    val PASSWORD: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("mail.password"))
            .description("Login password of the SMTP server.")
            .secret()
            .build()

    @JvmField
    val SENDER_NAME: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("mail.nickname"))
            .defaultValue("Stoxio")
            .description("Display name placed on the From header of outgoing mail.")
            .build()

    @JvmField
    val DAILY_RECIPIENT_LIMIT: AttributedConfigSpecification<Int, String> =
        ConfigSpecificationBuilder(ConfigKey.ofInt("mail.quota.daily-recipient-limit"))
            .defaultValue(0)
            .description("Maximum recipient deliveries per quota day. Zero disables the application quota.")
            .build()

    @JvmField
    val QUOTA_RESET_ZONE: AttributedConfigSpecification<String, String> =
        ConfigSpecificationBuilder(ConfigKey.ofString("mail.quota.reset-zone"))
            .defaultValue("UTC")
            .description("Time zone used to determine the mail quota day, for example 'Asia/Shanghai'.")
            .build()

    private val SPECIFICATIONS: List<AttributedConfigSpecification<*, *>> =
        listOf(
            SMTP_HOST,
            SMTP_PORT,
            SMTP_SSL_ENABLE,
            USERNAME,
            PASSWORD,
            SENDER_NAME,
            DAILY_RECIPIENT_LIMIT,
            QUOTA_RESET_ZONE,
        )

    @JvmStatic
    fun isDisabled(value: String?): Boolean {
        return value == null || value == DISABLED
    }
}
