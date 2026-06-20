/*
 * Copyright (C) 2026 RollW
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

package com.lamprism.stoxio.push.notification

/**
 * Category of a per-user notification, driving the icon shown in the bell. Carries no behavioural
 * meaning on the server.
 *
 * @author RollW
 */
enum class UserNotificationType {
    /**
     * General information, e.g. a scheduled reminder or a completed agent run.
     */
    INFO,

    /**
     * A price alert or other condition the user asked to be warned about.
     */
    ALERT,
}
