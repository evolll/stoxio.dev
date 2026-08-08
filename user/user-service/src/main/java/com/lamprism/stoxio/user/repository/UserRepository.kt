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

package com.lamprism.stoxio.user.repository

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
import jakarta.persistence.PersistenceContext
import java.util.Optional
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import org.springframework.stereotype.Repository
import org.springframework.data.domain.PageRequest as SpringPageRequest

/**
 * @author RollW
 */
@Repository
class UserRepository(
    userDao: UserDao
) : CommonRepository<UserEntity, Long>(userDao) {

    @PersistenceContext
    private lateinit var entityManager: EntityManager

    fun findByIdForUpdate(userId: Long): UserEntity? =
        entityManager.find(UserEntity::class.java, userId, LockModeType.PESSIMISTIC_WRITE)

    fun findAllPaged(pageRequest: PageRequest): Page<UserEntity> =
        findPage(null, pageRequest)

    fun searchBy(keyword: String, pageRequest: PageRequest): Page<UserEntity> =
        findPage(createSearchBySpec(keyword), pageRequest)

    fun findByUsername(username: String): Optional<UserEntity> {
        return findOne { root, _, criteriaBuilder ->
            criteriaBuilder.equal(root.get(UserEntity_.username), username)
        }
    }

    fun findByEmail(email: String): Optional<UserEntity> {
        return findOne { root, _, criteriaBuilder ->
            criteriaBuilder.equal(root.get(UserEntity_.email), email)
        }
    }

    fun isExistByEmail(email: String): Boolean {
        return findByEmail(email).isPresent
    }

    fun isExistByUsername(username: String): Boolean {
        return findByUsername(username).isPresent
    }

    fun hasUsers(): Boolean {
        return count() > 0
    }

    private fun findPage(
        specification: Specification<UserEntity>?,
        pageRequest: PageRequest,
    ): Page<UserEntity> {
        val page = if (specification == null) {
            findAll(createSpringPageRequest(pageRequest))
        } else {
            findAll(specification, createSpringPageRequest(pageRequest))
        }
        return Page(page.content, page.number, page.size, page.totalElements)
    }

    private fun createSpringPageRequest(pageRequest: PageRequest): SpringPageRequest =
        SpringPageRequest.of(pageRequest.page, pageRequest.size, LIST_SORT)

    private fun createSearchBySpec(keyword: String): Specification<UserEntity> =
        Specification<UserEntity> { root, _, builder ->
            val usernameMatches = builder.like(root.get(UserEntity_.username), keyword)
            val userId = keyword.toLongOrNull()
            if (userId == null) {
                usernameMatches
            } else {
                builder.or(builder.equal(root.get(UserEntity_.id), userId), usernameMatches)
            }
        }

    companion object {
        private val LIST_SORT: Sort = Sort.by(
            Sort.Order.desc(UserEntity_.REGISTERED_AT),
            Sort.Order.desc(UserEntity_.ID),
        )
    }
}
