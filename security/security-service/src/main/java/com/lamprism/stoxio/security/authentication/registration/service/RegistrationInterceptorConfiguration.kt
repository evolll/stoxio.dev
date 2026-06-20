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
import com.lamprism.stoxio.security.authentication.registration.DisabledRegistrationInterceptor
import com.lamprism.stoxio.security.authentication.registration.RegistrationConfigKeys
import com.lamprism.stoxio.security.authentication.registration.RegistrationOrder
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order

/**
 * Registers the [DisabledRegistrationInterceptor] as a config-driven bean so the registration
 * channel switch ([RegistrationConfigKeys.registrationEnabled]) actually takes effect. Its initial
 * state is read from config here; [RegistrationSettingListener] keeps it current at runtime.
 *
 * @author RollW
 */
@Configuration
class RegistrationInterceptorConfiguration {

    @Bean
    @Order(RegistrationOrder.DISABLED_CHANNEL)
    fun disabledRegistrationInterceptor(
        configReader: ConfigReader,
        registrationConfigKeys: RegistrationConfigKeys
    ): DisabledRegistrationInterceptor {
        return DisabledRegistrationInterceptor().apply {
            enabled = configReader.get(registrationConfigKeys.registrationEnabled, true)
        }
    }
}
