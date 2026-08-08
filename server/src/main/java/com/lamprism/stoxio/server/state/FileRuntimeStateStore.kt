package com.lamprism.stoxio.server.state

import com.lamprism.stoxio.runtime.RuntimeStateCorruptionException
import com.lamprism.stoxio.runtime.RuntimeStateException
import com.lamprism.stoxio.runtime.RuntimeStateKey
import com.lamprism.stoxio.runtime.RuntimeStateStore
import com.lamprism.stoxio.server.state.RuntimeStateFileFormat.RecordPointer
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import org.slf4j.LoggerFactory
import tools.jackson.databind.ObjectMapper

/**
 * Append-only, single-process [RuntimeStateStore]. Values are loaded by file offset and are never
 * kept in memory by the store.
 *
 * @author RollW
 */
class FileRuntimeStateStore private constructor(
    statePath: Path,
    private val objectMapper: ObjectMapper,
    private val compactionThresholdBytes: Long,
    private val compactionRatio: Int,
) : RuntimeStateStore {
    private val path = statePath.toAbsolutePath().normalize()
    private val format = RuntimeStateFileFormat(path)
    private val lock = ReentrantLock()
    private val index = HashMap<String, RecordPointer>()

    private var channel: FileChannel? = null
    private var totalRecordBytes = 0L
    private var liveRecordBytes = 0L
    private var initializationFailure: RuntimeStateException? = null
    private var closed = false

    constructor(
        statePath: Path,
        objectMapper: ObjectMapper,
    ) : this(
        statePath,
        objectMapper,
        DEFAULT_COMPACTION_THRESHOLD_BYTES,
        DEFAULT_COMPACTION_RATIO,
    )

    internal constructor(
        statePath: Path,
        objectMapper: ObjectMapper,
        compactionThresholdBytes: Long,
    ) : this(
        statePath,
        objectMapper,
        compactionThresholdBytes,
        DEFAULT_COMPACTION_RATIO,
    )

    override fun <T : Any> get(key: RuntimeStateKey<T>): T? = lock.withLock {
        val activeChannel = activeChannel()
        val pointer = index[key.name] ?: return null
        deserialize(key, checkedPayload(activeChannel, key.name, pointer))
    }

    override fun <T : Any> update(
        key: RuntimeStateKey<T>,
        updater: (T?) -> T,
    ): T = lock.withLock {
        val activeChannel = activeChannel()
        val current = index[key.name]?.let { pointer ->
            deserialize(key, checkedPayload(activeChannel, key.name, pointer))
        }
        val updated = updater(current)
        val payload = serialize(key, updated)
        append(activeChannel, key.name, format.encodePut(key.name, payload), payload.size)
        compactIfNeeded()
        updated
    }

    override fun remove(key: RuntimeStateKey<*>): Unit = lock.withLock {
        val activeChannel = activeChannel()
        if (!index.containsKey(key.name)) {
            return
        }
        append(activeChannel, key.name, format.encodeRemove(key.name), null)
        compactIfNeeded()
    }

    override fun close(): Unit = lock.withLock {
        if (closed) {
            return
        }
        closed = true
        channel?.close()
        channel = null
        index.clear()
    }

    private fun activeChannel(): FileChannel {
        check(!closed) { "Runtime state store is closed" }
        initializationFailure?.let { throw it }
        channel?.let { return it }
        return initialize()
    }

    private fun initialize(): FileChannel {
        val opened = try {
            path.parent?.let(Files::createDirectories)
            Files.deleteIfExists(compactionPath())
            open(path)
        } catch (cause: Exception) {
            val failure = RuntimeStateException("Failed to open runtime state file '$path'", cause)
            initializationFailure = failure
            throw failure
        }

        try {
            if (opened.size() == 0L) {
                writeHeader(opened)
            } else {
                rebuildIndex(opened)
            }
            opened.position(opened.size())
            channel = opened
            return opened
        } catch (cause: Exception) {
            runCatching { opened.close() }
            val failure = when (cause) {
                is RuntimeStateException -> cause
                else -> RuntimeStateException("Failed to initialize runtime state file '$path'", cause)
            }
            initializationFailure = failure
            throw failure
        }
    }

    private fun rebuildIndex(activeChannel: FileChannel) {
        verifyHeader(activeChannel)
        index.clear()
        totalRecordBytes = 0L
        var offset = format.fileHeaderSize.toLong()
        var fileSize = activeChannel.size()

        while (offset < fileSize) {
            val remaining = fileSize - offset
            if (remaining < format.recordPrefixSize) {
                truncateIncompleteTail(activeChannel, offset)
                fileSize = offset
                break
            }

            val prefix = format.decodePrefix(
                readBytes(activeChannel, offset, format.recordPrefixSize),
                offset,
            )

            val recordLength = format.recordPrefixSize + prefix.bodyLength
            if (offset + recordLength > fileSize) {
                truncateIncompleteTail(activeChannel, offset)
                fileSize = offset
                break
            }

            val body = readBytes(activeChannel, offset + format.recordPrefixSize, prefix.bodyLength)
            val decoded = format.decode(body, prefix.checksum, offset, recordLength)
            if (format.isPut(decoded.operation)) {
                index[decoded.key] = decoded.pointer
            } else {
                index.remove(decoded.key)
            }
            totalRecordBytes += recordLength
            offset += recordLength
        }

        liveRecordBytes = index.values.sumOf(RecordPointer::recordLength).toLong()
        if (fileSize != activeChannel.size()) {
            activeChannel.position(fileSize)
        }
    }

    private fun append(
        activeChannel: FileChannel,
        key: String,
        encoded: RuntimeStateFileFormat.EncodedRecord,
        payloadLength: Int?,
    ) {
        val originalSize = activeChannel.size()
        try {
            activeChannel.position(originalSize)
            writeFully(activeChannel, ByteBuffer.wrap(encoded.bytes))
            activeChannel.force(true)
        } catch (cause: Exception) {
            rollbackAppend(activeChannel, originalSize, cause)
        }

        val previous = index[key]
        totalRecordBytes += encoded.bytes.size
        if (payloadLength != null) {
            val pointer = format.pointerForAppend(originalSize, encoded, payloadLength)
            index[key] = pointer
            liveRecordBytes = liveRecordBytes - (previous?.recordLength ?: 0) + pointer.recordLength
        } else {
            index.remove(key)
            liveRecordBytes -= previous?.recordLength ?: 0
        }
    }

    private fun rollbackAppend(
        activeChannel: FileChannel,
        originalSize: Long,
        cause: Exception,
    ): Nothing {
        val rollback = runCatching {
            activeChannel.truncate(originalSize)
            activeChannel.position(originalSize)
            activeChannel.force(true)
        }
        if (rollback.isFailure) {
            val failure = RuntimeStateException(
                "Failed to append and restore runtime state file '$path'",
                cause,
            )
            failure.addSuppressed(rollback.exceptionOrNull()!!)
            initializationFailure = failure
            runCatching { activeChannel.close() }
            channel = null
            throw failure
        }
        throw RuntimeStateException("Failed to append runtime state '$path'", cause)
    }

    private fun readPayload(
        activeChannel: FileChannel,
        expectedKey: String,
        pointer: RecordPointer,
    ): ByteArray {
        val prefix = format.decodePrefix(
            readBytes(activeChannel, pointer.recordOffset, format.recordPrefixSize),
            pointer.recordOffset,
        )
        if (prefix.bodyLength != pointer.bodyLength) {
            throw RuntimeStateCorruptionException(
                "Runtime state record length changed at offset ${pointer.recordOffset} in '$path'",
            )
        }
        val body = readBytes(
            activeChannel,
            pointer.recordOffset + format.recordPrefixSize,
            prefix.bodyLength,
        )
        val decoded = format.decode(body, prefix.checksum, pointer.recordOffset, pointer.recordLength)
        if (!format.isPut(decoded.operation) || decoded.key != expectedKey) {
            throw RuntimeStateCorruptionException(
                "Runtime state index mismatch for '$expectedKey' in '$path'",
            )
        }
        val payloadStart = (
                decoded.pointer.payloadOffset - pointer.recordOffset - format.recordPrefixSize
                ).toInt()
        return body.copyOfRange(payloadStart, payloadStart + decoded.pointer.payloadLength)
    }

    private fun checkedPayload(
        activeChannel: FileChannel,
        expectedKey: String,
        pointer: RecordPointer,
    ): ByteArray = try {
        readPayload(activeChannel, expectedKey, pointer)
    } catch (cause: RuntimeStateCorruptionException) {
        initializationFailure = cause
        runCatching { activeChannel.close() }
            .onFailure(cause::addSuppressed)
        channel = null
        throw cause
    }

    private fun compactIfNeeded() {
        if (totalRecordBytes < compactionThresholdBytes) {
            return
        }
        val minimumWaste = liveRecordBytes * compactionRatio
        if (totalRecordBytes <= minimumWaste) {
            return
        }
        compact()
    }

    private fun compact() {
        val source = channel ?: return
        val temporaryPath = compactionPath()
        val orderedRecords = index.entries.sortedBy { (_, pointer) -> pointer.recordOffset }
        val replacementIndex = HashMap<String, RecordPointer>(orderedRecords.size)
        var targetOffset = format.fileHeaderSize.toLong()

        try {
            Files.deleteIfExists(temporaryPath)
            open(temporaryPath, truncate = true).use { target ->
                writeHeader(target)
                for ((key, pointer) in orderedRecords) {
                    checkedPayload(source, key, pointer)
                    target.position(targetOffset)
                    copy(source, target, pointer.recordOffset, pointer.recordLength)
                    val relativePayloadOffset = pointer.payloadOffset - pointer.recordOffset
                    replacementIndex[key] = pointer.copy(
                        recordOffset = targetOffset,
                        payloadOffset = targetOffset + relativePayloadOffset,
                    )
                    targetOffset += pointer.recordLength
                }
                target.force(true)
            }
        } catch (cause: Exception) {
            runCatching { Files.deleteIfExists(temporaryPath) }
                .onFailure(cause::addSuppressed)
            logger.warn("Failed to prepare runtime state compaction for {}", path, cause)
            return
        }

        source.close()
        channel = null
        try {
            Files.move(
                temporaryPath,
                path,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
            val reopened = open(path)
            reopened.position(reopened.size())
            channel = reopened
            index.clear()
            index.putAll(replacementIndex)
            totalRecordBytes = targetOffset - format.fileHeaderSize
            liveRecordBytes = totalRecordBytes
        } catch (cause: AtomicMoveNotSupportedException) {
            runCatching { Files.deleteIfExists(temporaryPath) }
                .onFailure(cause::addSuppressed)
            channel = open(path).also { it.position(it.size()) }
            logger.debug("Atomic runtime state compaction is unavailable for {}", path)
        } catch (cause: Exception) {
            runCatching { Files.deleteIfExists(temporaryPath) }
            val failure = RuntimeStateException(
                "Failed to replace compacted runtime state file '$path'",
                cause,
            )
            initializationFailure = failure
            runCatching { channel = open(path).also { it.position(it.size()) } }
                .onFailure(failure::addSuppressed)
            throw failure
        }
    }

    private fun copy(
        source: FileChannel,
        target: FileChannel,
        sourceOffset: Long,
        length: Int,
    ) {
        var readOffset = sourceOffset
        var remaining = length
        val buffer = ByteBuffer.allocate(minOf(COPY_BUFFER_SIZE, length))
        while (remaining > 0) {
            buffer.clear()
            buffer.limit(minOf(buffer.capacity(), remaining))
            val read = source.read(buffer, readOffset)
            if (read <= 0) {
                throw RuntimeStateCorruptionException("Runtime state record ended during compaction")
            }
            buffer.flip()
            writeFully(target, buffer)
            readOffset += read
            remaining -= read
        }
    }

    private fun verifyHeader(activeChannel: FileChannel) {
        if (activeChannel.size() < format.fileHeaderSize) {
            throw RuntimeStateCorruptionException("Runtime state file header is incomplete in '$path'")
        }
        format.verifyHeader(readBytes(activeChannel, 0, format.fileHeaderSize))
    }

    private fun writeHeader(target: FileChannel) {
        target.position(0)
        writeFully(target, format.header())
        target.force(true)
    }

    private fun truncateIncompleteTail(activeChannel: FileChannel, offset: Long) {
        logger.warn("Truncating incomplete runtime state tail at offset {} in {}", offset, path)
        activeChannel.truncate(offset)
        activeChannel.force(true)
        totalRecordBytes = offset - format.fileHeaderSize
    }

    private fun readBytes(
        source: FileChannel,
        offset: Long,
        size: Int,
    ): ByteArray {
        val buffer = ByteBuffer.allocate(size)
        var nextOffset = offset
        while (buffer.hasRemaining()) {
            val read = source.read(buffer, nextOffset)
            if (read < 0) {
                throw RuntimeStateCorruptionException(
                    "Runtime state file ended unexpectedly at offset $nextOffset in '$path'",
                )
            }
            if (read == 0) {
                continue
            }
            nextOffset += read
        }
        return buffer.array()
    }

    private fun writeFully(target: FileChannel, buffer: ByteBuffer) {
        while (buffer.hasRemaining()) {
            target.write(buffer)
        }
    }

    private fun open(target: Path, truncate: Boolean = false): FileChannel {
        val options = mutableSetOf(
            StandardOpenOption.CREATE,
            StandardOpenOption.READ,
            StandardOpenOption.WRITE,
        )
        if (truncate) {
            options += StandardOpenOption.TRUNCATE_EXISTING
        }
        return FileChannel.open(target, options)
    }

    private fun <T : Any> serialize(key: RuntimeStateKey<T>, value: T): ByteArray = try {
        objectMapper.writeValueAsBytes(value)
    } catch (cause: Exception) {
        throw RuntimeStateException("Failed to serialize runtime state '${key.name}'", cause)
    }

    private fun <T : Any> deserialize(key: RuntimeStateKey<T>, value: ByteArray): T = try {
        objectMapper.readValue(value, key.type)
    } catch (cause: Exception) {
        throw RuntimeStateException("Failed to deserialize runtime state '${key.name}'", cause)
    }

    private fun compactionPath(): Path = path.resolveSibling(path.fileName.toString() + COMPACTION_SUFFIX)

    private companion object {
        private val logger = LoggerFactory.getLogger(FileRuntimeStateStore::class.java)
        private const val COPY_BUFFER_SIZE = 8_192
        private const val DEFAULT_COMPACTION_THRESHOLD_BYTES = 8L * 1_024 * 1_024
        private const val DEFAULT_COMPACTION_RATIO = 4
        private const val COMPACTION_SUFFIX = ".compacting"
    }
}
