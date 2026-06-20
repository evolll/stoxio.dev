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

package com.lamprism.stoxio.security.authentication.registration.service

import com.lamprism.stoxio.config.ConfigReader
import com.lamprism.stoxio.config.event.ConfigValueChangedEvent
import com.lamprism.stoxio.security.authentication.registration.DisabledRegistrationInterceptor
import com.lamprism.stoxio.security.authentication.registration.RegistrationConfigKeys
import org.springframework.context.ApplicationListener
import org.springframework.stereotype.Component

/**
 * Keeps the [DisabledRegistrationInterceptor] in sync with [RegistrationConfigKeys.REGISTRATION_ENABLED]
 * so toggling the registration channel through the config system takes effect without a restart.
 * The value is re-read from the config layers rather than taken from the event, since a reset
 * carries a null value.
 *
 * @author RollW
 */
@Component
class RegistrationSettingListener(
    private val disabledRegistrationInterceptor: DisabledRegistrationInterceptor,
    private val configReader: ConfigReader,
    private val registrationConfigKeys: RegistrationConfigKeys
) : ApplicationListener<ConfigValueChangedEvent<*, *>> {

    override fun onApplicationEvent(event: ConfigValueChangedEvent<*, *>) {
        if (event.specification.key.name == RegistrationConfigKeys.REGISTRATION_ENABLED) {
            disabledRegistrationInterceptor.enabled =
                configReader.get(registrationConfigKeys.registrationEnabled, true)
        }
    }
}
