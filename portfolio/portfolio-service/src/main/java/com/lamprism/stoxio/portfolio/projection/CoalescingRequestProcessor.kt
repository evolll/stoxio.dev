package com.lamprism.stoxio.portfolio.projection

import java.util.concurrent.ConcurrentHashMap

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
        val state = states.computeIfAbsent(key) { RequestState() }
        if (!begin(state)) {
            return null
        }
        try {
            var result: T? = null
            while (true) {
                val requestedVersion = synchronized(state) { state.requestedVersion }
                val current = action()
                result = result?.let { previous -> merge(previous, current) } ?: current
                if (!requiresAnotherPass(key, state, requestedVersion)) {
                    return result
                }
            }
        } catch (cause: Throwable) {
            completeAfterFailure(key, state)
            throw cause
        }
    }

    private fun begin(state: RequestState): Boolean = synchronized(state) {
        state.requestedVersion++
        if (state.running) {
            return@synchronized false
        }
        state.running = true
        true
    }

    private fun requiresAnotherPass(key: K, state: RequestState, requestedVersion: Long): Boolean = synchronized(state) {
        if (state.requestedVersion > requestedVersion) {
            return@synchronized true
        }
        state.running = false
        states.remove(key, state)
        false
    }

    private fun completeAfterFailure(key: K, state: RequestState) {
        synchronized(state) {
            state.running = false
            states.remove(key, state)
        }
    }

    private class RequestState {
        var requestedVersion: Long = 0L
        var running: Boolean = false
    }
}
