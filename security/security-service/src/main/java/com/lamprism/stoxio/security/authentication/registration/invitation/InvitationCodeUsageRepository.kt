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

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository
import org.springframework.data.domain.PageRequest as SpringPageRequest

/**
 * @author RollW
 */
@Repository
class InvitationCodeUsageRepository(
    invitationCodeUsageDao: InvitationCodeUsageDao
) : CommonRepository<InvitationCodeUsageEntity, Long>(invitationCodeUsageDao) {

    fun countByInvitationCodeId(invitationCodeId: Long): Long {
        return count { root, _, cb ->
            cb.equal(root.get(InvitationCodeUsageEntity_.invitationCodeId), invitationCodeId)
        }
    }

    fun findByInvitationCodeId(invitationCodeId: Long, pageRequest: PageRequest): Page<InvitationCodeUsageEntity> {
        val springPage = findAll(
            { root, _, cb ->
                cb.equal(root.get(InvitationCodeUsageEntity_.invitationCodeId), invitationCodeId)
            },
            SpringPageRequest.of(pageRequest.page, pageRequest.size, USAGE_SORT),
        )
        return Page(springPage.content, springPage.number, springPage.size, springPage.totalElements)
    }

    fun findAllByUserId(userId: Long): List<InvitationCodeUsageEntity> {
        return findAll(
            { root, _, cb ->
                cb.equal(root.get(InvitationCodeUsageEntity_.userId), userId)
            },
            Sort.by(Sort.Direction.DESC, InvitationCodeUsageEntity_.CREATED_AT),
        )
    }

    fun findByUserId(userId: Long, pageRequest: PageRequest): Page<InvitationCodeUsageEntity> {
        val springPage = findAll(
            { root, _, cb ->
                cb.equal(root.get(InvitationCodeUsageEntity_.userId), userId)
            },
            SpringPageRequest.of(pageRequest.page, pageRequest.size, USAGE_SORT),
        )
        return Page(springPage.content, springPage.number, springPage.size, springPage.totalElements)
    }

    fun countByUserId(userId: Long): Long {
        return count { root, _, cb ->
            cb.equal(root.get(InvitationCodeUsageEntity_.userId), userId)
        }
    }

    companion object {
        private val USAGE_SORT = Sort.by(
            Sort.Direction.DESC,
            InvitationCodeUsageEntity_.CREATED_AT,
            InvitationCodeUsageEntity_.ID,
        )
    }
}
