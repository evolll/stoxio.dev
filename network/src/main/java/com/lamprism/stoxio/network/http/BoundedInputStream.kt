package com.lamprism.stoxio.network.http

import java.io.IOException
import java.io.InputStream

/**
 * Wraps an [InputStream] and fails once more than [maxBytes] have been read.
 *
 * This keeps streaming callers memory-safe without forcing them to buffer the full response.
 *
 * @author RollW
 */
class BoundedInputStream(
    private val delegate: InputStream,
    private val maxBytes: Int,
) : InputStream() {

    private var bytesRead: Long = 0

    @Throws(IOException::class)
    override fun read(): Int {
        val value = delegate.read()
        if (value != -1) {
            countBytes(1)
        }
        return value
    }

    @Throws(IOException::class)
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val read = delegate.read(buffer, offset, length)
        if (read > 0) {
            countBytes(read)
        }
        return read
    }

    override fun close() {
        delegate.close()
    }

    private fun countBytes(count: Int) {
        bytesRead += count
        if (bytesRead > maxBytes) {
            throw ResponseBodyTooLargeException(maxBytes)
        }
    }
}
