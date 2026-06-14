package com.lamprism.stoxio.common.data

/**
 * Pagination parameters. Zero-indexed page number.
 *
 * @author RollW
 */
data class PageRequest(
    val page: Int = 0,
    val size: Int = 20,
) {
    init {
        require(page >= 0) { "Page index must not be negative" }
        require(size in 1..500) { "Page size must be between 1 and 500" }
    }

    fun offset(): Long = page.toLong() * size
}
