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

package com.lamprism.stoxio.user

/**
 * Key-value preference store. Each user has zero or more (key, value) pairs.
 *
 * @author RollW
 */
interface UserPreferenceProvider {

    /**
     * Returns the value for [key], or [default] when no value has been set.
     */
    fun get(userId: Long, key: String, default: String? = null): String?

    /**
     * Returns all preference pairs for the user.
     */
    fun getAll(userId: Long): Map<String, String>

    /**
     * Sets a preference key to a value. Creates or updates.
     */
    fun set(userId: Long, key: String, value: String)

    /**
     * Removes a preference key.
     */
    fun remove(userId: Long, key: String)
}
