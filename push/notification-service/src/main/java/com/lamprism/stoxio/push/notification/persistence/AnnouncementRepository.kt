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
import com.lamprism.stoxio.push.notification.AnnouncementVisibility
import java.time.Instant
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * @author RollW
 */
@Repository
class AnnouncementRepository(
    announcementDao: AnnouncementDao,
) : CommonRepository<AnnouncementEntity, Long>(announcementDao) {

    fun findByResourceId(resourceId: String): AnnouncementEntity? {
        return findOne { root, _, cb ->
            cb.equal(root.get(AnnouncementEntity_.resourceId), resourceId)
        }.orElse(null)
    }

    /**
     * Every announcement, newest first. For admin management.
     */
    fun listAll(): List<AnnouncementEntity> {
        return findAll(LIST_SORT)
    }

    /**
     * Announcements that are enabled and whose publish window contains [now]: published at or before
     * [now], and either never-expiring or expiring after [now]. Newest first.
     */
    fun listActive(now: Instant): List<AnnouncementEntity> {
        return findAll(
            { root, _, cb ->
                cb.and(
                    root.get(AnnouncementEntity_.visibility).`in`(
                        listOf(AnnouncementVisibility.BANNER, AnnouncementVisibility.ALL),
                    ),
                    cb.lessThanOrEqualTo(root.get(AnnouncementEntity_.publishedAt), now),
                    cb.or(
                        cb.isNull(root.get(AnnouncementEntity_.expiresAt)),
                        cb.greaterThan(root.get(AnnouncementEntity_.expiresAt), now),
                    ),
                )
            },
            LIST_SORT,
        )
    }

    /**
     * Announcements published at or before [now], newest first. The notification feed shows these
     * regardless of the enabled flag so a user can still see an announcement that was just disabled.
     */
    fun listPublished(now: Instant): List<AnnouncementEntity> {
        return findAll(
            { root, _, cb ->
                cb.lessThanOrEqualTo(root.get(AnnouncementEntity_.publishedAt), now)
            },
            LIST_SORT,
        )
    }

    companion object {
        private val LIST_SORT: Sort = Sort.by(Sort.Direction.DESC, AnnouncementEntity_.PUBLISHED_AT)
    }
}
