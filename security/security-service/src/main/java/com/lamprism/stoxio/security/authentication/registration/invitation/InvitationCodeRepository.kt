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

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.common.data.CommonRepository
import java.util.Optional
import org.springframework.data.domain.PageRequest as SpringPageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * @author RollW
 */
@Repository
class InvitationCodeRepository(
    invitationCodeDao: InvitationCodeDao
) : CommonRepository<InvitationCodeEntity, Long>(invitationCodeDao) {

    fun findByCode(code: String): Optional<InvitationCodeEntity> {
        return findOne { root, _, cb ->
            cb.equal(root.get(InvitationCodeEntity_.code), code)
        }
    }

    fun findByCreatedBy(createdBy: Long?, pageRequest: PageRequest): Page<InvitationCodeEntity> {
        val springPage = findAll(
            { root, _, cb ->
                if (createdBy == null) {
                    cb.conjunction()
                } else {
                    cb.equal(root.get(InvitationCodeEntity_.createdBy), createdBy)
                }
            },
            SpringPageRequest.of(pageRequest.page, pageRequest.size, LIST_SORT),
        )
        return Page(springPage.content, springPage.number, springPage.size, springPage.totalElements)
    }

    companion object {
        private val LIST_SORT = Sort.by(
            Sort.Direction.DESC,
            InvitationCodeEntity_.CREATED_AT,
            InvitationCodeEntity_.ID,
        )
    }
}
