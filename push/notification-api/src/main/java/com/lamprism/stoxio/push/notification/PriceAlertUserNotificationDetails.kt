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

package com.lamprism.stoxio.push.notification

import com.lamprism.stoxio.common.Money

/**
 * Evidence captured when a price alert is triggered.
 *
 * @author RollW
 */
data class PriceAlertUserNotificationDetails(
    val instrumentId: String,
    val targetPrice: Money,
    val observedPrice: Money,
    override val schemaVersion: Int = UserNotificationDetails.CURRENT_SCHEMA_VERSION,
    override val kind: UserNotificationDetailsKind = UserNotificationDetailsKind.PRICE_ALERT,
) : UserNotificationDetails {
    init {
        require(instrumentId.isNotBlank()) {
            "Price alert notification instrument id must not be blank."
        }
        require(kind == UserNotificationDetailsKind.PRICE_ALERT) {
            "Price alert notification details must use the PRICE_ALERT kind."
        }
    }
}
