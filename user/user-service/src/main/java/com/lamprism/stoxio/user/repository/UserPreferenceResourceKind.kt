package com.lamprism.stoxio.user.repository

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object UserPreferenceResourceKind : SystemResourceKind {
    override fun getName(): String = "USER_PREFERENCE"
    override fun getAliases(): List<String> = listOf()
}
