package com.lamprism.stoxio.user.repository

import java.io.Serializable

data class UserPreferenceId(
    val userId: Long = 0,
    val prefKey: String = "",
) : Serializable
