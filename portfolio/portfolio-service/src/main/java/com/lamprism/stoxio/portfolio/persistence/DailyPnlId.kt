package com.lamprism.stoxio.portfolio.persistence

import java.io.Serializable
import java.time.LocalDate

data class DailyPnlId(
    val userId: Long = 0,
    val instrumentId: String = "",
    val date: LocalDate = LocalDate.EPOCH,
) : Serializable
