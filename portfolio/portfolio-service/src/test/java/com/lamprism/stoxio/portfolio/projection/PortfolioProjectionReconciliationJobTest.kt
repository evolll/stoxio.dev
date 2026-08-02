package com.lamprism.stoxio.portfolio.projection

import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlRefresher
import com.lamprism.stoxio.portfolio.holding.projection.HoldingLotProjectionGate
import com.lamprism.stoxio.runtime.RuntimeStateKey
import com.lamprism.stoxio.runtime.RuntimeStateStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.mockito.Mockito

/**
 * Verifies durable cursor progression for portfolio projection reconciliation.
 *
 * @author RollW
 */
class PortfolioProjectionReconciliationJobTest {
    @Test
    fun `resumes from persisted cursor after runner recreation`() {
        val cursor = Mockito.mock(ActivePortfolioUserCursor::class.java)
        val holdingLotProjectionGate = Mockito.mock(HoldingLotProjectionGate::class.java)
        val dailyPnlRefresher = Mockito.mock(DailyPnlRefresher::class.java)
        val runtimeStateStore = InMemoryRuntimeStateStore()
        val firstBatch = (1L..10L).toList()
        Mockito.`when`(cursor.after(null, BATCH_SIZE)).thenReturn(firstBatch)
        Mockito.`when`(cursor.after(10L, BATCH_SIZE)).thenReturn(listOf(11L))

        createJob(cursor, holdingLotProjectionGate, dailyPnlRefresher, runtimeStateStore)
            .run(Mockito.mock(JobContext::class.java))
        assertEquals(10L, runtimeStateStore.value(CURSOR_KEY))

        createJob(cursor, holdingLotProjectionGate, dailyPnlRefresher, runtimeStateStore)
            .run(Mockito.mock(JobContext::class.java))

        Mockito.verify(cursor).after(10L, BATCH_SIZE)
        Mockito.verify(holdingLotProjectionGate).ensureCurrentForUser(11L)
        Mockito.verify(dailyPnlRefresher).ensureCurrent(11L)
        assertNull(runtimeStateStore.value(CURSOR_KEY))
    }

    private fun createJob(
        cursor: ActivePortfolioUserCursor,
        holdingLotProjectionGate: HoldingLotProjectionGate,
        dailyPnlRefresher: DailyPnlRefresher,
        runtimeStateStore: RuntimeStateStore,
    ): PortfolioProjectionReconciliationJob {
        return PortfolioProjectionReconciliationJob(
            cursor,
            holdingLotProjectionGate,
            dailyPnlRefresher,
            runtimeStateStore,
        )
    }

    private class InMemoryRuntimeStateStore : RuntimeStateStore {
        private val values = mutableMapOf<String, Any>()

        override fun <T : Any> get(key: RuntimeStateKey<T>): T? {
            return key.type.cast(values[key.name])
        }

        override fun <T : Any> update(key: RuntimeStateKey<T>, updater: (T?) -> T): T {
            val updated = updater(get(key))
            values[key.name] = updated
            return updated
        }

        override fun remove(key: RuntimeStateKey<*>) {
            values.remove(key.name)
        }

        override fun close() = Unit

        fun <T : Any> value(key: RuntimeStateKey<T>): T? = get(key)
    }

    companion object {
        private const val BATCH_SIZE = 10
        private val CURSOR_KEY = RuntimeStateKey(
            "portfolio.projection-reconciliation.after-user-id",
            Long::class.javaObjectType,
        )
    }
}
