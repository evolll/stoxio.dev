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

package com.lamprism.stoxio.push.notification.service

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.push.notification.Announcement
import com.lamprism.stoxio.push.notification.AnnouncementProvider
import com.lamprism.stoxio.push.notification.AnnouncementType
import com.lamprism.stoxio.push.notification.AnnouncementVisibility
import com.lamprism.stoxio.push.notification.UserAnnouncement
import com.lamprism.stoxio.push.notification.persistence.AnnouncementEntity
import com.lamprism.stoxio.push.notification.persistence.AnnouncementReadEntity
import com.lamprism.stoxio.push.notification.persistence.AnnouncementReadRepository
import com.lamprism.stoxio.push.notification.persistence.AnnouncementRepository
import java.time.Instant
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tech.rollw.common.web.CommonErrorCode

/**
 * @author RollW
 */
@Service
class AnnouncementProviderImpl(
    private val announcementRepository: AnnouncementRepository,
    private val announcementReadRepository: AnnouncementReadRepository,
    private val identifierGenerator: IdentifierGenerator,
) : AnnouncementProvider {

    @Transactional
    override fun create(
        type: AnnouncementType,
        title: String,
        content: String,
        visibility: AnnouncementVisibility,
        publishedAt: Instant?,
        expiresAt: Instant?,
    ): Announcement {
        val entity = AnnouncementEntity().apply {
            this.resourceId = identifierGenerator.nextId()
            this.type = type
            this.title = title
            this.content = content
            this.visibility = visibility
            this.publishedAt = publishedAt ?: Instant.now()
            this.expiresAt = expiresAt
        }
        return announcementRepository.save(entity)
    }

    @Transactional
    override fun update(
        resourceId: String,
        type: AnnouncementType,
        title: String,
        content: String,
        visibility: AnnouncementVisibility,
        publishedAt: Instant?,
        expiresAt: Instant?,
    ): Announcement {
        val entity = require(resourceId)
        entity.type = type
        entity.title = title
        entity.content = content
        entity.visibility = visibility
        entity.publishedAt = publishedAt ?: entity.publishedAt
        entity.expiresAt = expiresAt
        return announcementRepository.save(entity)
    }

    @Transactional
    override fun setVisibility(resourceId: String, visibility: AnnouncementVisibility): Announcement {
        val entity = require(resourceId)
        entity.visibility = visibility
        return announcementRepository.save(entity)
    }

    @Transactional
    override fun delete(resourceId: String) {
        val entity = require(resourceId)
        announcementRepository.delete(entity)
    }

    override fun get(resourceId: String): Announcement {
        return require(resourceId)
    }

    override fun list(): List<Announcement> {
        return announcementRepository.listAll()
    }

    override fun listActive(): List<Announcement> {
        return announcementRepository.listActive(Instant.now())
    }

    override fun listForUser(userId: Long): List<UserAnnouncement> {
        val published = announcementRepository.listPublished(Instant.now())
        val readUntil = readUntil(userId)
        return published.map { UserAnnouncement(it, !it.publishedAt.isAfter(readUntil)) }
    }

    override fun countUnread(userId: Long): Long {
        val published = announcementRepository.listPublished(Instant.now())
        if (published.isEmpty()) {
            return 0
        }
        val readUntil = readUntil(userId)
        return published.count { it.publishedAt.isAfter(readUntil) }.toLong()
    }

    @Transactional
    override fun markRead(userId: Long, resourceId: String) {
        val entity = require(resourceId)
        // Reading one announcement catches the watermark up to its publish instant, so every
        // announcement published at or before it is also considered seen.
        advanceWatermark(userId, entity.publishedAt)
    }

    @Transactional
    override fun markAllRead(userId: Long) {
        advanceWatermark(userId, Instant.now())
    }

    /**
     * Moves the user's read watermark forward to [target], never backward. Creates the row on first
     * read; a concurrent insert that trips the per-user unique constraint is retried as an advance
     * of the now-existing row.
     */
    private fun advanceWatermark(userId: Long, target: Instant) {
        val row = announcementReadRepository.findByUser(userId)
        if (row != null) {
            if (row.readUntil.isBefore(target)) {
                row.readUntil = target
                announcementReadRepository.save(row)
            }
            return
        }
        val fresh = AnnouncementReadEntity().apply {
            this.userId = userId
            this.readUntil = target
        }
        try {
            announcementReadRepository.save(fresh)
        } catch (ignored: DataIntegrityViolationException) {
            val existing = announcementReadRepository.findByUser(userId) ?: return
            if (existing.readUntil.isBefore(target)) {
                existing.readUntil = target
                announcementReadRepository.save(existing)
            }
        }
    }

    private fun readUntil(userId: Long): Instant {
        return announcementReadRepository.findByUser(userId)?.readUntil ?: Instant.EPOCH
    }

    private fun require(resourceId: String): AnnouncementEntity {
        return announcementRepository.findByResourceId(resourceId)
            ?: throw StoxioException(CommonErrorCode.ERROR_NOT_FOUND, "Announcement not found: $resourceId")
    }
}
