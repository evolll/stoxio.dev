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

import com.lamprism.stoxio.common.data.CommonRepository
import org.springframework.stereotype.Repository

/**
 * @author RollW
 */
@Repository
class AnnouncementReadRepository(
    announcementReadDao: AnnouncementReadDao,
) : CommonRepository<AnnouncementReadEntity, Long>(announcementReadDao) {

    /**
     * The single bitset row for [userId], or null when the user has never read an announcement.
     */
    fun findByUser(userId: Long): AnnouncementReadEntity? {
        return findOne { root, _, cb ->
            cb.equal(root.get(AnnouncementReadEntity_.userId), userId)
        }.orElse(null)
    }
}
