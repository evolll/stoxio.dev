package com.lamprism.stoxio.market.macro.policy

import java.time.Instant

/**
 * Decides whether an existing macroeconomic series is due for a remote refresh.
 *
 * @author RollW
 */
interface MacroRefreshStrategy {

    fun shouldRefresh(lastSuccessfulAt: Instant?, now: Instant): Boolean
}
