package com.lamprism.stoxio.runtime

/**
 * Stores small node-local runtime values that must survive process restarts.
 *
 * @author RollW
 */
interface RuntimeStateStore : AutoCloseable {
    fun <T : Any> get(key: RuntimeStateKey<T>): T?

    fun <T : Any> update(
        key: RuntimeStateKey<T>,
        updater: (T?) -> T,
    ): T

    fun remove(key: RuntimeStateKey<*>)

    override fun close()
}
