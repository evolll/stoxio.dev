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

package com.lamprism.stoxio.push.notification.persistence

import com.lamprism.stoxio.push.notification.GeneralUserNotificationDetails
import com.lamprism.stoxio.push.notification.UserNotificationDetails
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Converts typed user notification details to the JSON stored with a notification.
 *
 * @author RollW
 */
@Converter
@Component
class UserNotificationDetailsConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<UserNotificationDetails, String> {

    override fun convertToDatabaseColumn(attribute: UserNotificationDetails?): String {
        val details = attribute ?: GeneralUserNotificationDetails()
        validate(details)
        return objectMapper.writeValueAsString(details)
    }

    override fun convertToEntityAttribute(dbData: String?): UserNotificationDetails {
        require(!dbData.isNullOrBlank()) { "User notification details are required." }
        val details = objectMapper.readValue(dbData, UserNotificationDetails::class.java)
        validate(details)
        return details
    }

    private fun validate(details: UserNotificationDetails) {
        require(details.schemaVersion == UserNotificationDetails.CURRENT_SCHEMA_VERSION) {
            "Unsupported user notification details schema version ${details.schemaVersion}."
        }
    }
}
