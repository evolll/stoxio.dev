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

package com.lamprism.stoxio

import java.time.Instant

/**
 * Carries creation and update instants. Times are stored as [Instant] (a UTC point in time) so they
 * are unambiguous across time zones and databases; callers format to a local zone for display.
 *
 * @author RollW
 */
interface TimeAttributed {
    val createdAt: Instant

    val updatedAt: Instant

    companion object {
        @JvmField
        val NONE_TIME: Instant = Instant.EPOCH
    }
}
