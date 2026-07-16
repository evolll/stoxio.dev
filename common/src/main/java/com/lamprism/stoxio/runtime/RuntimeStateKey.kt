package com.lamprism.stoxio.runtime

/**
 * Typed identifier for one bounded runtime state value.
 *
 * @author RollW
 */
data class RuntimeStateKey<T : Any>(
    val name: String,
    val type: Class<T>,
) {
    init {
        require(name.isNotBlank()) { "name must not be blank" }
    }
}
