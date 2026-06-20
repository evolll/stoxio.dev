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

package com.lamprism.stoxio.security.authentication.registration.invitation

import com.lamprism.stoxio.config.ConfigReader
import com.lamprism.stoxio.security.authentication.registration.Registration
import com.lamprism.stoxio.security.authentication.registration.RegistrationConfigKeys
import com.lamprism.stoxio.security.authentication.registration.RegistrationException
import com.lamprism.stoxio.security.authentication.registration.RegistrationInterceptor
import com.lamprism.stoxio.security.authentication.registration.RegistrationOrder
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * Validates the invitation code carried by a registration before the user is built. When invitation
 * is required by config, a missing code is rejected; any supplied code is validated. This only
 * checks usability and never consumes a use; the actual usage is recorded after the user is created
 * (see [InvitationCodeProvider.recordUsage]) so a later failure does not leak a use.
 *
 * @author RollW
 */
@Service
@Order(RegistrationOrder.INVITATION_CODE)
class InvitationCodeRegistrationInterceptor(
    private val configReader: ConfigReader,
    private val registrationConfigKeys: RegistrationConfigKeys,
    private val invitationCodeProvider: InvitationCodeProvider
) : RegistrationInterceptor {

    override fun preRegistration(registration: Registration): Registration {
        val code = registration.invitationCode
        val required = configReader.get(registrationConfigKeys.invitationRequired, false)
        if (code.isNullOrBlank()) {
            if (required) {
                throw RegistrationException("An invitation code is required to register.")
            }
            return registration
        }
        invitationCodeProvider.validate(code)
        return registration
    }
}
