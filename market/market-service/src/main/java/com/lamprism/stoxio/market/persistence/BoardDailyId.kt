package com.lamprism.stoxio.market.persistence

import java.io.Serializable
import java.time.LocalDate

data class BoardDailyId(
    val boardId: String = "",
    val date: LocalDate = LocalDate.EPOCH,
) : Serializable
