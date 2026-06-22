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

package com.lamprism.stoxio.security.authentication.registration

import com.lamprism.stoxio.config.AttributedConfigSpecification
import com.lamprism.stoxio.config.ConfigKey
import com.lamprism.stoxio.config.ConfigSpecificationBuilder
import com.lamprism.stoxio.config.ConfigSpecificationSupplier
import org.springframework.stereotype.Component

/**
 * Registration policy the security module contributes to the aggregated config system. Drives the
 * registration channel switch, the invitation requirement, and whether email activation is needed.
 *
 * @author RollW
 */
@Component
object RegistrationConfigKeys : ConfigSpecificationSupplier {

    override val specifications: List<AttributedConfigSpecification<*, *>>
        get() = SPECIFICATIONS

    const val PREFIX = "registration."

    @JvmField
    val REGISTRATION_ENABLED: AttributedConfigSpecification<Boolean, String> =
        ConfigSpecificationBuilder(ConfigKey.ofBoolean("registration.enabled"))
            .defaultValue(true)
            .description("Whether the registration channel is open. When false, all registration is rejected.")
            .build()

    @JvmField
    val INVITATION_REQUIRED: AttributedConfigSpecification<Boolean, String> =
        ConfigSpecificationBuilder(ConfigKey.ofBoolean("registration.invitation.required"))
            .defaultValue(false)
            .description("Whether a valid invitation code is required to register.")
            .build()

    @JvmField
    val EMAIL_VERIFICATION_REQUIRED: AttributedConfigSpecification<Boolean, String> =
        ConfigSpecificationBuilder(ConfigKey.ofBoolean("registration.email-verification.required"))
            .defaultValue(true)
            .description("Whether a new account stays disabled until the user confirms via the activation email.")
            .build()

    private val SPECIFICATIONS: List<AttributedConfigSpecification<*, *>> =
        listOf(REGISTRATION_ENABLED, INVITATION_REQUIRED, EMAIL_VERIFICATION_REQUIRED)
}
