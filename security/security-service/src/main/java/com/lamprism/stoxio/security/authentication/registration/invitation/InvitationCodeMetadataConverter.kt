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

import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * @author RollW
 */
@Converter
@Component
class InvitationCodeMetadataConverter(
    private val objectMapper: ObjectMapper,
) : AttributeConverter<InvitationCodeMetadata?, String?> {

    override fun convertToDatabaseColumn(attribute: InvitationCodeMetadata?): String? =
        attribute?.let { objectMapper.writeValueAsString(it) }

    override fun convertToEntityAttribute(dbData: String?): InvitationCodeMetadata? {
        if (dbData.isNullOrBlank()) {
            return null
        }
        return objectMapper.readValue(dbData, InvitationCodeMetadata::class.java)
    }
}
