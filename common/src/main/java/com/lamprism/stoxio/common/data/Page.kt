package com.lamprism.stoxio.common.data

/**
 * A page of results. Mirrors Spring Data's Page but lives in our common module so service APIs
 * can return paged data without depending on Spring Data directly.
 *
 * @author RollW
 */
data class Page<T>(
    val content: List<T>,
    val page: Int,
    val size: Int,
    val total: Long,
) {
    val totalPages: Int
        get() = if (size == 0) 0 else ((total + size - 1) / size).toInt()

    fun <R> map(transform: (T) -> R): Page<R> {
        return Page(content.map(transform), page, size, total)
    }
}
