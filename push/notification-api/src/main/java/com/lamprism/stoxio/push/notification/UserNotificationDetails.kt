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

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

/**
 * Versioned typed details persisted with a user notification.
 *
 * @author RollW
 */
@JsonTypeInfo(
    use = JsonTypeInfo.Id.NAME,
    include = JsonTypeInfo.As.EXISTING_PROPERTY,
    property = "kind",
    visible = true,
)
@JsonSubTypes(
    JsonSubTypes.Type(value = GeneralUserNotificationDetails::class, name = "GENERAL"),
    JsonSubTypes.Type(value = PriceAlertUserNotificationDetails::class, name = "PRICE_ALERT"),
)
sealed interface UserNotificationDetails {
    val schemaVersion: Int

    val kind: UserNotificationDetailsKind

    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
    }
}
