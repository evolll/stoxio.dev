package com.lamprism.stoxio.server.web.controller.notification.model

import com.lamprism.stoxio.push.notification.AnnouncementType
import com.lamprism.stoxio.push.notification.AnnouncementVisibility
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.time.Instant

/**
 * Payload to create or replace an announcement. [publishedAt] defaults to "now" when omitted, and a
 * null [expiresAt] means the announcement never expires.
 *
 * @author RollW
 */
data class AnnouncementRequest(
    @field:NotNull
    val type: AnnouncementType = AnnouncementType.INFO,
    @field:NotBlank
    @field:Size(max = 256)
    val title: String = "",
    val content: String = "",
    val visibility: AnnouncementVisibility = AnnouncementVisibility.ALL,
    val publishedAt: Instant? = null,
    val expiresAt: Instant? = null,
)
