package com.lamprism.stoxio.network.health

import com.lamprism.stoxio.runtime.RuntimeStateException
import com.lamprism.stoxio.runtime.RuntimeStateKey
import com.lamprism.stoxio.runtime.RuntimeStateStore
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Verifies restart recovery and fail-open behavior of [SourceHealthMonitor].
 *
 * @author RollW
 */
class SourceHealthMonitorTest {

    @Test
    fun `restores a suspension and permits one recovery probe`() {
        val store = InMemoryRuntimeStateStore()
        val firstMonitor = monitor(store, INITIAL_TIME)
        repeat(3) {
            firstMonitor.recordFailure(SOURCE_KEY)
        }
        val suspendedUntil = firstMonitor.status(SOURCE_KEY).suspendedUntil
        assertNotNull(suspendedUntil)

        val restartedDuringCooldown = monitor(store, INITIAL_TIME.plusSeconds(30))
        assertNull(restartedDuringCooldown.tryAcquire(SOURCE_KEY))

        val restartedAfterCooldown = monitor(store, suspendedUntil.plusSeconds(1))
        val probe = restartedAfterCooldown.tryAcquire(SOURCE_KEY)
        assertNotNull(probe)
        assertNull(restartedAfterCooldown.tryAcquire(SOURCE_KEY))

        restartedAfterCooldown.recordSuccess(probe)
        val recovered = monitor(store, suspendedUntil.plusSeconds(2)).status(SOURCE_KEY)
        assertEquals(SourceHealthState.ACTIVE, recovered.state)
        assertEquals(0, recovered.consecutiveFailures)
    }

    @Test
    fun `restores a disabled source`() {
        val store = InMemoryRuntimeStateStore()
        monitor(store, INITIAL_TIME).recordFailure(
            SOURCE_KEY,
            SourceFailureKind.AUTHENTICATION_ERROR,
        )

        val restarted = monitor(store, INITIAL_TIME.plusSeconds(60))

        assertEquals(SourceHealthState.DISABLED, restarted.status(SOURCE_KEY).state)
        assertNull(restarted.tryAcquire(SOURCE_KEY))
    }

    @Test
    fun `remains available when runtime state cannot be read`() {
        val monitor = monitor(FailingRuntimeStateStore(), INITIAL_TIME)

        assertNotNull(monitor.tryAcquire(SOURCE_KEY))
    }

    @Test
    fun `records success on the channel used after request fallback`() {
        val monitor = monitor(InMemoryRuntimeStateStore(), INITIAL_TIME)
        val context = SourceRequestContext.forKey(SOURCE_KEY.withChannel("proxy"))
        val permit = monitor.tryAcquire(context.effectiveKey(), context)

        assertNotNull(permit)
        context.bindChannel("direct")
        monitor.recordSuccess(permit)

        assertEquals(
            SourceHealthState.ACTIVE,
            monitor.status(SOURCE_KEY.withChannel("direct")).state,
        )
    }

    private fun monitor(
        store: RuntimeStateStore,
        instant: Instant,
    ): SourceHealthMonitor = SourceHealthMonitor(
        Clock.fixed(instant, ZoneOffset.UTC),
        store,
    )

    private class InMemoryRuntimeStateStore : RuntimeStateStore {
        private val states = HashMap<String, Any>()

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
            updated
        }

        override fun remove(key: RuntimeStateKey<*>) {
            synchronized(states) {
                states.remove(key.name)
            }
        }

        override fun close() = Unit
    }

    private class FailingRuntimeStateStore : RuntimeStateStore {
        override fun <T : Any> get(key: RuntimeStateKey<T>): T? {
            throw RuntimeStateException("State is unavailable")
        }

        override fun <T : Any> update(
            key: RuntimeStateKey<T>,
            updater: (T?) -> T,
        ): T {
            throw RuntimeStateException("State is unavailable")
        }

        override fun remove(key: RuntimeStateKey<*>) {
            throw RuntimeStateException("State is unavailable")
        }

        override fun close() = Unit
    }

    private companion object {
        private val INITIAL_TIME: Instant = Instant.parse("2026-07-16T12:00:00Z")
        private val SOURCE_KEY = SourceHealthKey("market", "test-source")
    }
}
