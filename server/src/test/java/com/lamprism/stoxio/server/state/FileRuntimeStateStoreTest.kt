package com.lamprism.stoxio.server.state

import com.lamprism.stoxio.runtime.RuntimeStateCorruptionException
import com.lamprism.stoxio.runtime.RuntimeStateKey
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.json.JsonMapper

/**
 * Verifies durable and recoverable behavior of [FileRuntimeStateStore].
 *
 * @author RollW
 */
class FileRuntimeStateStoreTest {
    @TempDir
    lateinit var temporaryDirectory: Path

    private val objectMapper: ObjectMapper = JsonMapper.builder()
        .findAndAddModules()
        .build()

    @Test
    fun `persists updates and removals across restarts`() {
        val path = statePath()
        FileRuntimeStateStore(path, objectMapper).use { store ->
            store.update(TEST_KEY) { TestState(1, "first") }
            store.update(TEST_KEY) { current -> current!!.copy(count = current.count + 1) }
        }

        FileRuntimeStateStore(path, objectMapper).use { store ->
            assertEquals(TestState(2, "first"), store.get(TEST_KEY))
            store.remove(TEST_KEY)
        }

        FileRuntimeStateStore(path, objectMapper).use { store ->
            assertNull(store.get(TEST_KEY))
        }
    }

    @Test
    fun `truncates an incomplete trailing record`() {
        val path = statePath()
        FileRuntimeStateStore(path, objectMapper).use { store ->
            store.update(TEST_KEY) { TestState(7, "durable") }
        }
        val committedSize = Files.size(path)
        Files.write(path, byteArrayOf(1, 2, 3), StandardOpenOption.APPEND)

        FileRuntimeStateStore(path, objectMapper).use { store ->
            assertEquals(TestState(7, "durable"), store.get(TEST_KEY))
        }

        assertEquals(committedSize, Files.size(path))
    }

    @Test
    fun `rejects a checksum mismatch`() {
        val path = statePath()
        FileRuntimeStateStore(path, objectMapper).use { store ->
            store.update(TEST_KEY) { TestState(3, "checksum") }
        }
        val bytes = Files.readAllBytes(path)
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        Files.write(path, bytes, StandardOpenOption.TRUNCATE_EXISTING)

        FileRuntimeStateStore(path, objectMapper).use { store ->
            assertFailsWith<RuntimeStateCorruptionException> {
                store.get(TEST_KEY)
            }
            assertFailsWith<RuntimeStateCorruptionException> {
                store.update(TEST_KEY) { TestState(4, "blocked") }
            }
        }
    }

    @Test
    fun `serializes concurrent updates to one key`() {
        val path = statePath()
        FileRuntimeStateStore(path, objectMapper).use { store ->
            val executor = Executors.newFixedThreadPool(4)
            try {
                val updates = List(40) {
                    executor.submit {
                        store.update(TEST_KEY) { current ->
                            TestState((current?.count ?: 0) + 1, "concurrent")
                        }
                    }
                }
                updates.forEach { it.get() }
            } finally {
                executor.shutdownNow()
            }

            assertEquals(40, store.get(TEST_KEY)?.count)
        }
    }

    @Test
    fun `compacts obsolete records without changing the value`() {
        val path = statePath()
        FileRuntimeStateStore(path, objectMapper, compactionThresholdBytes = 256).use { store ->
            repeat(30) { count ->
                store.update(TEST_KEY) { TestState(count, "x".repeat(80)) }
            }
        }
        val compactedSize = Files.size(path)

        FileRuntimeStateStore(path, objectMapper).use { store ->
            assertEquals(29, store.get(TEST_KEY)?.count)
        }

        assertTrue(compactedSize < 1_024)
    }

    private fun statePath(): Path = temporaryDirectory.resolve("runtime.state")

    private data class TestState(
        val count: Int = 0,
        val label: String = "",
    )

    private companion object {
        private val TEST_KEY = RuntimeStateKey("test.state", TestState::class.java)
    }
}
