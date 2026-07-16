package com.lamprism.stoxio.push.mail

import com.lamprism.stoxio.config.ConfigReader
import com.lamprism.stoxio.runtime.RuntimeStateKey
import com.lamprism.stoxio.runtime.RuntimeStateStore
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.mockito.Mockito

/**
 * Verifies daily mail quota boundaries and rollover behavior.
 *
 * @author RollW
 */
class RuntimeStateMailDeliveryQuotaTest {

    @Test
    fun `rejects a delivery that exceeds the daily recipient limit`() {
        val store = InMemoryRuntimeStateStore()
        val quota = quota(limit = 3, store = store, instant = DAY_ONE)

        quota.consume(1)
        quota.consume(2)

        val exception = assertFailsWith<MailQuotaExceededException> {
            quota.consume(1)
        }
        assertEquals(3, exception.dailyLimit)
        assertEquals(3, exception.consumedRecipients)
        assertEquals(1, exception.requestedRecipients)
    }

    @Test
    fun `starts a fresh quota on the next reset-zone day`() {
        val store = InMemoryRuntimeStateStore()
        quota(limit = 2, store = store, instant = DAY_ONE).consume(2)

        quota(limit = 2, store = store, instant = DAY_TWO).consume(2)
    }

    @Test
    fun `does not access state when the quota is disabled`() {
        val store = InMemoryRuntimeStateStore()

        quota(limit = 0, store = store, instant = DAY_ONE).consume(100)

        assertEquals(0, store.updateCount)
    }

    private fun quota(
        limit: Int,
        store: RuntimeStateStore,
        instant: Instant,
    ): RuntimeStateMailDeliveryQuota {
        val configReader = Mockito.mock(ConfigReader::class.java)
        Mockito.`when`(
            configReader[MailConfigKeys.DAILY_RECIPIENT_LIMIT, 0]
        ).thenReturn(limit)
        Mockito.`when`(
            configReader[MailConfigKeys.QUOTA_RESET_ZONE, "UTC"]
        ).thenReturn("UTC")
        return RuntimeStateMailDeliveryQuota(
            configReader,
            store,
            Clock.fixed(instant, ZoneOffset.UTC),
        )
    }

    private class InMemoryRuntimeStateStore : RuntimeStateStore {
        private val states = HashMap<String, Any>()
        var updateCount: Int = 0
            private set

        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> get(key: RuntimeStateKey<T>): T? = synchronized(states) {
            states[key.name] as T?
        }

        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> update(
            key: RuntimeStateKey<T>,
            updater: (T?) -> T,
        ): T = synchronized(states) {
            val updated = updater(states[key.name] as T?)
            states[key.name] = updated
            updateCount++
            updated
        }

        override fun remove(key: RuntimeStateKey<*>) {
            synchronized(states) {
                states.remove(key.name)
            }
        }

        override fun close() = Unit
    }

    private companion object {
        private val DAY_ONE: Instant = Instant.parse("2026-07-16T12:00:00Z")
        private val DAY_TWO: Instant = Instant.parse("2026-07-17T12:00:00Z")
    }
}
