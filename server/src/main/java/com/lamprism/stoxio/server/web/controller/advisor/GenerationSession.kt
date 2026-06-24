package com.lamprism.stoxio.server.web.controller.advisor

import com.lamprism.stoxio.server.web.controller.advisor.model.ChatStreamEvent
import java.time.Instant
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import org.springframework.http.MediaType
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import tools.jackson.databind.ObjectMapper

/**
 * One in-flight generation, decoupled from any single SSE connection. The generation runs on a
 * background thread and pushes events here regardless of whether a client is currently attached; the
 * session is the source of truth (an append-only, sequenced event buffer), and each HTTP request
 * (the initial POST or a later resume) supplies its own fresh [SseEmitter] that this session replays
 * the unseen tail into and then drives live. Emitter objects are never reused across requests; only
 * the buffer persists, which is what lets a client navigate away or refresh and reconnect mid-answer.
 *
 * All buffer mutation, sequence assignment, emitter swapping and heartbeat (re)scheduling happen
 * under a single [lock] so the generation thread (append), a request thread (attach/detach) and the
 * heartbeat thread never race. [status], [completedAt] and [startedAt] are volatile so the registry
 * sweep can read them without contending for the lock.
 *
 * @author RollW
 */
class GenerationSession(
    val conversationId: String,
    val userId: Long,
    private val objectMapper: ObjectMapper,
    private val heartbeats: ScheduledExecutorService,
) {

    enum class Status { RUNNING, COMPLETE, ERROR, ABORTED }

    private data class Buffered(val seq: Long, val event: ChatStreamEvent)

    private val lock = Any()
    private val buffer = ArrayList<Buffered>()
    private var nextSeq = 0L
    private var bufferedBytes = 0L
    private var capped = false
    private var emitter: SseEmitter? = null
    private var heartbeatTask: ScheduledFuture<*>? = null

    @Volatile
    var status: Status = Status.RUNNING
        private set

    @Volatile
    var completedAt: Instant? = null
        private set

    val startedAt: Instant = Instant.now()

    // Cooperative-cancellation flag. Set by the stop endpoint; the generation thread polls it via
    // [isCancelled] at its streaming checkpoints (token forwarding and before tool execution) and
    // unwinds on the next checkpoint. The library exposes no hard cancellation handle.
    @Volatile
    private var cancelled = false

    fun isCancelled(): Boolean = cancelled

    fun markCancelled() {
        cancelled = true
    }

    /**
     * Appends one generated event: assigns it the next sequence number, buffers it, forwards it to
     * the currently attached emitter (detaching on send failure, since that means the client is
     * gone), and transitions to a terminal state on a [ChatStreamEvent.Done]/[ChatStreamEvent.Error].
     * Called on the generation thread for every event.
     */
    fun append(event: ChatStreamEvent) {
        synchronized(lock) {
            if (capped && event !is ChatStreamEvent.Done && event !is ChatStreamEvent.Error) {
                // Buffer is full: stop retaining intermediate events. Generation still finishes and
                // persists server-side; the client falls back to history for the full transcript.
                return
            }
            val record = Buffered(nextSeq++, event)
            buffer.add(record)
            bufferedBytes += estimateSize(event)
            enforceCapLocked()
            emitter?.let { sink ->
                if (!sendTo(sink, record)) {
                    detachLocked(sink)
                }
            }
            when (event) {
                is ChatStreamEvent.Done -> markTerminalLocked(Status.COMPLETE)
                is ChatStreamEvent.Error -> markTerminalLocked(Status.ERROR)
                else -> {}
            }
        }
    }

    /**
     * Attaches a fresh emitter, atomically with replay so no event is missed or duplicated: under the
     * lock it first replays every buffered event with `seq > afterSeq` (so a full-refresh client
     * passes `afterSeq = -1` to replay everything), then (if generation is still running) installs
     * the emitter as the live sink and starts its heartbeat. If generation already finished, the
     * terminal event is in the replayed tail, so the emitter is simply completed and not retained.
     */
    fun attach(newEmitter: SseEmitter, afterSeq: Long) {
        synchronized(lock) {
            for (record in buffer) {
                if (record.seq > afterSeq) {
                    if (!sendTo(newEmitter, record)) {
                        // Client of this resume request already gone; do not go live.
                        return
                    }
                }
            }
            if (status != Status.RUNNING) {
                runCatching { newEmitter.complete() }
                return
            }
            detachLocked(emitter)
            emitter = newEmitter
            startHeartbeatLocked(newEmitter)
        }
    }

    fun detach(target: SseEmitter) {
        synchronized(lock) {
            detachLocked(target)
        }
    }

    // -- Internals (all callers hold the lock) --

    private fun detachLocked(target: SseEmitter?) {
        // Identity check: a late callback on a stale emitter must not clear a freshly attached one.
        if (target != null && emitter === target) {
            emitter = null
            heartbeatTask?.cancel(false)
            heartbeatTask = null
        }
    }

    private fun markTerminalLocked(newStatus: Status) {
        status = newStatus
        completedAt = Instant.now()
        runCatching { emitter?.complete() }
        emitter = null
        heartbeatTask?.cancel(false)
        heartbeatTask = null
    }

    private fun startHeartbeatLocked(sink: SseEmitter) {
        heartbeatTask?.cancel(false)
        heartbeatTask = heartbeats.scheduleAtFixedRate(
            {
                synchronized(lock) {
                    // Only ping the still-current sink; a stale tick is a no-op. The ping doubles as a
                    // disconnect probe during long tool calls where no token flows.
                    if (emitter === sink) {
                        val alive = runCatching {
                            sink.send(SseEmitter.event().comment("ping"))
                        }.isSuccess
                        if (!alive) {
                            detachLocked(sink)
                        }
                    }
                }
            },
            HEARTBEAT_SECONDS,
            HEARTBEAT_SECONDS,
            TimeUnit.SECONDS,
        )
    }

    /** Sends one buffered record as an SSE frame, its sequence number carried as the SSE id so the
     * browser echoes it back as Last-Event-ID. Returns false if the connection is dead. */
    private fun sendTo(sink: SseEmitter, record: Buffered): Boolean = runCatching {
        sink.send(
            SseEmitter.event()
                .id(record.seq.toString())
                .data(objectMapper.writeValueAsString(record.event), MediaType.APPLICATION_JSON),
        )
    }.isSuccess

    /**
     * Caps buffer growth without ever dropping from the head: head-dropping would break the
     * `seq > afterSeq` replay contract and silently corrupt a resume. Instead, on overflow it appends
     * a synthetic terminal error and stops buffering further intermediate events.
     */
    private fun enforceCapLocked() {
        if (capped || bufferedBytes <= MAX_BUFFER_BYTES) {
            return
        }
        capped = true
        val record = Buffered(nextSeq++, ChatStreamEvent.Error(CAP_MESSAGE))
        buffer.add(record)
        emitter?.let { sink ->
            if (!sendTo(sink, record)) {
                detachLocked(sink)
            }
        }
        markTerminalLocked(Status.ERROR)
    }

    private fun estimateSize(event: ChatStreamEvent): Long = when (event) {
        is ChatStreamEvent.Token -> event.text.length.toLong()
        is ChatStreamEvent.Thinking -> event.text.length.toLong()
        is ChatStreamEvent.Tool ->
            (event.name.length + (event.args?.length ?: 0) + (event.resultPreview?.length ?: 0)).toLong()

        is ChatStreamEvent.Ask -> event.questions.sumOf { question ->
            question.question.length + question.options.sumOf { it.label.length + (it.description?.length ?: 0) }
        }.toLong()

        else -> 16L
    }

    companion object {
        /** Heartbeat period, well under typical proxy idle timeouts so a live connection stays open. */
        private const val HEARTBEAT_SECONDS = 15L

        /** Per-session buffer cap. One turn of text + thinking + truncated tool previews fits easily;
         * a pathological run hits the cap and falls back to history rather than exhausting heap. */
        private const val MAX_BUFFER_BYTES = 1_048_576L

        private const val CAP_MESSAGE = "stream too large to buffer; reload to view the full transcript"
    }
}
