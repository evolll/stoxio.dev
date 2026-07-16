package com.lamprism.stoxio.server.state

import com.lamprism.stoxio.runtime.RuntimeStateCorruptionException
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.util.zip.CRC32C

/**
 * Encodes and validates the framed records stored in a runtime state file.
 *
 * @author RollW
 */
internal class RuntimeStateFileFormat(statePath: Path) {
    private val path = statePath.toAbsolutePath().normalize()

    val fileHeaderSize: Int
        get() = FILE_HEADER_SIZE

    val recordPrefixSize: Int
        get() = RECORD_PREFIX_SIZE

    fun header(): ByteBuffer {
        val header = ByteBuffer.allocate(FILE_HEADER_SIZE)
            .put(FILE_MAGIC)
            .putInt(FILE_FORMAT_VERSION)
        header.flip()
        return header
    }

    fun verifyHeader(bytes: ByteArray) {
        if (bytes.size != FILE_HEADER_SIZE) {
            throw RuntimeStateCorruptionException("Runtime state file header is incomplete in '$path'")
        }
        val header = ByteBuffer.wrap(bytes)
        val magic = ByteArray(FILE_MAGIC.size)
        header.get(magic)
        if (!magic.contentEquals(FILE_MAGIC)) {
            throw RuntimeStateCorruptionException("Runtime state file has an unknown header in '$path'")
        }
        val formatVersion = header.int
        if (formatVersion != FILE_FORMAT_VERSION) {
            throw RuntimeStateCorruptionException(
                "Unsupported runtime state file format $formatVersion in '$path'",
            )
        }
    }

    fun decodePrefix(bytes: ByteArray, recordOffset: Long): RecordPrefix {
        if (bytes.size != RECORD_PREFIX_SIZE) {
            throw RuntimeStateCorruptionException(
                "Runtime state record prefix is incomplete at offset $recordOffset in '$path'",
            )
        }
        val prefix = ByteBuffer.wrap(bytes)
        val bodyLength = prefix.int
        if (bodyLength < METADATA_SIZE || bodyLength > MAX_RECORD_BODY_BYTES) {
            throw RuntimeStateCorruptionException(
                "Invalid runtime state record length at offset $recordOffset in '$path'",
            )
        }
        return RecordPrefix(bodyLength, prefix.int)
    }

    fun encodePut(key: String, payload: ByteArray): EncodedRecord =
        encode(key, PUT_OPERATION, payload)

    fun encodeRemove(key: String): EncodedRecord =
        encode(key, REMOVE_OPERATION, EMPTY_PAYLOAD)

    fun decode(
        body: ByteArray,
        expectedChecksum: Int,
        recordOffset: Long,
        recordLength: Int,
    ): DecodedRecord {
        verifyChecksum(body, expectedChecksum, recordOffset)
        if (body.size < METADATA_SIZE) {
            throw RuntimeStateCorruptionException(
                "Runtime state record is too short at offset $recordOffset in '$path'",
            )
        }
        val buffer = ByteBuffer.wrap(body)
        val operation = buffer.get()
        val keyLength = buffer.int
        val payloadLength = buffer.int
        validateMetadata(operation, keyLength, payloadLength, body.size, recordOffset)

        val keyBytes = ByteArray(keyLength)
        buffer.get(keyBytes)
        val key = String(keyBytes, StandardCharsets.UTF_8)
        if (key.isBlank()) {
            throw RuntimeStateCorruptionException(
                "Runtime state record contains a blank key at offset $recordOffset in '$path'",
            )
        }
        val payloadOffset = recordOffset + RECORD_PREFIX_SIZE + METADATA_SIZE + keyLength
        return DecodedRecord(
            operation = operation,
            key = key,
            pointer = RecordPointer(
                recordOffset = recordOffset,
                recordLength = recordLength,
                bodyLength = body.size,
                payloadOffset = payloadOffset,
                payloadLength = payloadLength,
            ),
        )
    }

    fun isPut(operation: Byte): Boolean = operation == PUT_OPERATION

    fun pointerForAppend(
        recordOffset: Long,
        encoded: EncodedRecord,
        payloadLength: Int,
    ): RecordPointer = RecordPointer(
        recordOffset = recordOffset,
        recordLength = encoded.bytes.size,
        bodyLength = encoded.bodyLength,
        payloadOffset = recordOffset + encoded.payloadOffset,
        payloadLength = payloadLength,
    )

    private fun encode(
        key: String,
        operation: Byte,
        payload: ByteArray,
    ): EncodedRecord {
        val keyBytes = key.toByteArray(StandardCharsets.UTF_8)
        require(keyBytes.isNotEmpty() && keyBytes.size <= MAX_KEY_BYTES) {
            "Runtime state key must contain between 1 and $MAX_KEY_BYTES UTF-8 bytes"
        }
        require(payload.size <= MAX_PAYLOAD_BYTES) {
            "Runtime state payload exceeds $MAX_PAYLOAD_BYTES bytes"
        }

        val bodyLength = METADATA_SIZE + keyBytes.size + payload.size
        val body = ByteBuffer.allocate(bodyLength)
            .put(operation)
            .putInt(keyBytes.size)
            .putInt(payload.size)
            .put(keyBytes)
            .put(payload)
            .array()
        val record = ByteBuffer.allocate(RECORD_PREFIX_SIZE + bodyLength)
            .putInt(bodyLength)
            .putInt(checksum(body))
            .put(body)
            .array()
        return EncodedRecord(
            bytes = record,
            bodyLength = bodyLength,
            payloadOffset = RECORD_PREFIX_SIZE + METADATA_SIZE + keyBytes.size,
        )
    }

    private fun validateMetadata(
        operation: Byte,
        keyLength: Int,
        payloadLength: Int,
        bodyLength: Int,
        recordOffset: Long,
    ) {
        if (operation != PUT_OPERATION && operation != REMOVE_OPERATION) {
            throw RuntimeStateCorruptionException(
                "Unknown runtime state operation at offset $recordOffset in '$path'",
            )
        }
        if (keyLength <= 0 || keyLength > MAX_KEY_BYTES) {
            throw RuntimeStateCorruptionException(
                "Invalid runtime state key length at offset $recordOffset in '$path'",
            )
        }
        if (payloadLength < 0 || payloadLength > MAX_PAYLOAD_BYTES) {
            throw RuntimeStateCorruptionException(
                "Invalid runtime state payload length at offset $recordOffset in '$path'",
            )
        }
        if (operation == REMOVE_OPERATION && payloadLength != 0) {
            throw RuntimeStateCorruptionException(
                "Runtime state remove record contains a payload at offset $recordOffset in '$path'",
            )
        }
        val expectedLength = METADATA_SIZE.toLong() + keyLength + payloadLength
        if (expectedLength != bodyLength.toLong()) {
            throw RuntimeStateCorruptionException(
                "Runtime state record boundaries are invalid at offset $recordOffset in '$path'",
            )
        }
    }

    private fun verifyChecksum(body: ByteArray, expected: Int, recordOffset: Long) {
        if (checksum(body) != expected) {
            throw RuntimeStateCorruptionException(
                "Runtime state checksum mismatch at offset $recordOffset in '$path'",
            )
        }
    }

    private fun checksum(bytes: ByteArray): Int {
        val checksum = CRC32C()
        checksum.update(bytes)
        return checksum.value.toInt()
    }

    data class RecordPrefix(
        val bodyLength: Int,
        val checksum: Int,
    )

    data class RecordPointer(
        val recordOffset: Long,
        val recordLength: Int,
        val bodyLength: Int,
        val payloadOffset: Long,
        val payloadLength: Int,
    )

    data class DecodedRecord(
        val operation: Byte,
        val key: String,
        val pointer: RecordPointer,
    )

    data class EncodedRecord(
        val bytes: ByteArray,
        val bodyLength: Int,
        val payloadOffset: Int,
    )

    private companion object {
        private val FILE_MAGIC = "STXSTATE".toByteArray(StandardCharsets.US_ASCII)
        private val EMPTY_PAYLOAD = byteArrayOf()
        private const val FILE_FORMAT_VERSION = 1
        private const val FILE_HEADER_SIZE = 12
        private const val RECORD_PREFIX_SIZE = 8
        private const val METADATA_SIZE = 9
        private const val PUT_OPERATION: Byte = 1
        private const val REMOVE_OPERATION: Byte = 2
        private const val MAX_KEY_BYTES = 1_024
        private const val MAX_PAYLOAD_BYTES = 1_048_576
        private const val MAX_RECORD_BODY_BYTES = METADATA_SIZE + MAX_KEY_BYTES + MAX_PAYLOAD_BYTES
    }
}
