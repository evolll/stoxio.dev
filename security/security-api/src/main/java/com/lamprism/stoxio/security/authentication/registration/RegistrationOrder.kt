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

/**
 * Order constants for the registration interceptor chain. Lower runs first: the channel switch
 * gates everything, the invitation check validates before the user is built, and the first-user
 * promotion runs last so it sees the final registration.
 *
 * @author RollW
 */
object RegistrationOrder {
    const val DISABLED_CHANNEL = 10
    const val INVITATION_CODE = 20
    const val FIRST_USER = 30
}
