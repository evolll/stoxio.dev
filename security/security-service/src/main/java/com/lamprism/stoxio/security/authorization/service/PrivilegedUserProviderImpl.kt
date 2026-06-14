/*
 * Copyright (C) 2023 RollW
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

package com.lamprism.stoxio.security.authorization.service

import com.lamprism.stoxio.security.authorization.PrivilegeAttributedUser
import com.lamprism.stoxio.security.authorization.PrivilegedUser
import com.lamprism.stoxio.security.authorization.PrivilegedUserProvider
import com.lamprism.stoxio.user.UserIdentity
import com.lamprism.stoxio.user.UserProvider
import org.springframework.stereotype.Service

/**
 * @author RollW
 */
@Service
class PrivilegedUserProviderImpl(
    private val userProvider: UserProvider
) : PrivilegedUserProvider {
    override fun loadPrivilegedUserByUsername(username: String): PrivilegedUser {
        val user = userProvider.getUser(username)
        return PrivilegeAttributedUser(user)
    }

    override fun loadPrivilegedUserById(id: Long): PrivilegedUser {
        val user = userProvider.getUser(id)
        return PrivilegeAttributedUser(user)
    }

    override fun loadPrivilegedUser(userIdentity: UserIdentity): PrivilegedUser {
        if (userIdentity is PrivilegedUser) {
            return userIdentity
        }
        return loadPrivilegedUserById(userIdentity.userId)
    }
}