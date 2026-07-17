package com.lamprism.stoxio.portfolio.projection

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Coalesces concurrent requests for one key while ensuring a request arriving during processing
 * receives a subsequent pass.
 *
 * @author RollW
 */
internal class CoalescingRequestProcessor<K> {

    private val states = ConcurrentHashMap<K, RequestState>()

    fun process(key: K, action: () -> Unit) {
        process(key, action) { _, _ -> Unit }
    }

    fun <T : Any> process(key: K, action: () -> T, merge: (T, T) -> T): T? {
        val state = states.compute(key) { _, current ->
            (current ?: RequestState()).also { requestState ->
                requestState.requestedVersion.incrementAndGet()
            }
        }!!
        if (!state.running.compareAndSet(false, true)) {
            return null
        }
        var result: T? = null
        try {
            while (true) {
                val requestedVersion = state.requestedVersion.get()
                val current = action()
                result = result?.let { previous -> merge(previous, current) } ?: current
                if (removeIfUnchanged(key, state, requestedVersion)) {
                    return result
                }
            }
        } catch (cause: Throwable) {
            states.remove(key, state)
            throw cause
        }
    }

    private fun removeIfUnchanged(key: K, state: RequestState, requestedVersion: Long): Boolean {
        if (state.requestedVersion.get() != requestedVersion) {
            return false
        }
        val removed = AtomicBoolean(false)
        states.computeIfPresent(key) { _, current ->
            if (current === state && current.requestedVersion.get() == requestedVersion) {
                removed.set(true)
                null
            } else {
                current
            }
        }
        return removed.get()
    }

    private class RequestState {
        val requestedVersion = AtomicLong()
        val running = AtomicBoolean()
    }
}
