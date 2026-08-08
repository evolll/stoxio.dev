package com.lamprism.stoxio.server.web.controller.advisor

import com.lamprism.stoxio.agent.context.InternalContextBlocks
import com.lamprism.stoxio.agent.context.usage.ConversationContextUsageEstimator
import com.lamprism.stoxio.agent.history.ChatMessage
import com.lamprism.stoxio.agent.history.ChatMessageContent
import com.lamprism.stoxio.agent.history.ContentBlockType
import com.lamprism.stoxio.agent.history.ConversationOrganizer
import com.lamprism.stoxio.agent.history.ConversationReader
import com.lamprism.stoxio.agent.history.ConversationWriter
import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.service.AdvisoryService
import com.lamprism.stoxio.agent.snapshot.DirectiveSnapshotProvider
import com.lamprism.stoxio.common.StoxioErrorCode
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.security.authorization.PrivilegedUser
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.StoxioSystemExceptionHandler
import com.lamprism.stoxio.server.web.controller.advisor.model.AnswerRequest
import com.lamprism.stoxio.server.web.controller.advisor.model.ChatMessageView
import com.lamprism.stoxio.server.web.controller.advisor.model.ChatRequest
import com.lamprism.stoxio.server.web.controller.advisor.model.ChatStreamEvent
import com.lamprism.stoxio.server.web.controller.advisor.model.ContextUsageView
import com.lamprism.stoxio.server.web.controller.advisor.model.ConversationView
import com.lamprism.stoxio.server.web.controller.advisor.model.DirectiveSnapshotView
import com.lamprism.stoxio.server.web.controller.advisor.model.ModelProfileView
import com.lamprism.stoxio.server.web.controller.advisor.model.SwitchBranchRequest
import com.lamprism.stoxio.server.web.controller.advisor.model.UpdateConversationRequest
import jakarta.validation.Valid
import org.slf4j.LoggerFactory
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import tech.rollw.common.web.CommonErrorCode
import tools.jackson.databind.ObjectMapper

/**
 * Investment advisor endpoints. Chat delegates to the advisory service, scoping the conversation
 * to the authenticated user so multi-user deployments never share context; the history endpoints
 * expose that user's own conversations and transcripts. Restricted to authenticated users.
 *
 * @author RollW
 */
@Api
class AdvisorController(
    private val advisoryService: AdvisoryService,
    private val conversationReader: ConversationReader,
    private val conversationWriter: ConversationWriter,
    private val conversationOrganizer: ConversationOrganizer,
    private val generationRegistry: ActiveGenerationRegistry,
    private val generatingStatusPublisher: GeneratingStatusPublisher,
    private val aiModelProvider: AiModelProvider,
    private val contextUsageEstimator: ConversationContextUsageEstimator,
    private val directiveSnapshotProvider: DirectiveSnapshotProvider,
    private val objectMapper: ObjectMapper,
) {

    /**
     * Streams an investment answer as SSE. Every data line is a [ChatStreamEvent] JSON object
     * discriminated by the "type" field.
     *
     * The generation runs on a background thread and is decoupled from this SSE connection: all events
     * flow through an [ActiveGenerationRegistry] session that buffers them with sequence numbers, so a
     * client that navigates away or refreshes can reconnect via [resume] and replay the answer so far
     * rather than wait for the whole turn to finish. The session owns the emitter lifecycle (replay,
     * heartbeat, completion); this method just wires each generation callback into `session.append`.
     */
    @PostMapping("/advisor/chat", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun chat(
        @Valid @RequestBody request: ChatRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): SseEmitter =
        streamInto(
            user = user,
            question = request.question,
            conversationId = request.conversationId,
            context = request.context,
            parentMessageId = request.parentMessageId,
            modelResourceId = resolveModelResourceId(request.modelResourceId),
        )

    /**
     * Answers a question batch the advisor asked via the user_ask tool and resumes the paused
     * conversation. The answers are appended as the user_ask tool result, not as a user message.
     * Streams the continuation as SSE, the same protocol as [chat]. Ownership is enforced as not-found.
     */
    @PostMapping("/advisor/conversations/{conversationId}/answer", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun answer(
        @PathVariable conversationId: String,
        @Valid @RequestBody request: AnswerRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): ResponseEntity<SseEmitter> {
        if (!conversationReader.isOwner(conversationId, user.userId)) {
            return ResponseEntity.notFound().build()
        }
        return ResponseEntity.ok(
            streamAnswerInto(
                user = user,
                conversationId = conversationId,
                request = request,
                modelResourceId = resolveModelResourceId(request.modelResourceId),
            ),
        )
    }

    private fun streamAnswerInto(
        user: PrivilegedUser,
        conversationId: String,
        request: AnswerRequest,
        modelResourceId: String,
    ): SseEmitter {
        val emitter = SseEmitter(STREAM_TIMEOUT_MS)
        var session: GenerationSession? = null
        emitter.onCompletion { session?.detach(emitter) }
        emitter.onTimeout { session?.detach(emitter) }
        emitter.onError { session?.detach(emitter) }

        advisoryService.answerAskStreaming(
            userId = user.userId,
            conversationId = conversationId,
            askId = request.askId,
            answers = request.answers,
            modelResourceId = modelResourceId,
            cancellation = { session?.isCancelled() ?: false },
            onConversationReady = { id ->
                val newSession = generationRegistry.startOrReject(id, user.userId, emitter)
                session = newSession
                newSession.append(ChatStreamEvent.Conversation(id))
                generatingStatusPublisher.publishFor(user.userId)
            },
            onToken = { chunk ->
                session?.append(ChatStreamEvent.Token(chunk))
            },
            onThinking = { text ->
                session?.append(ChatStreamEvent.Thinking(text))
            },
            onToolStart = { name, args ->
                session?.append(ChatStreamEvent.Tool("start", name, args = args))
            },
            onToolEnd = { name, resultPreview ->
                session?.append(ChatStreamEvent.Tool("end", name, resultPreview = resultPreview))
            },
            onComplete = { id, metadata ->
                session?.append(ChatStreamEvent.Done(id, metadata, contextUsageView(id, modelResourceId)))
                generatingStatusPublisher.publishFor(user.userId)
            },
            onAsk = { ask ->
                session?.append(ChatStreamEvent.Ask(ask.askId, ask.questions))
            },
            onError = onError@{ error ->
                if (StoxioSystemExceptionHandler.isClientAbort(error)) {
                    logger.debug("Client disconnected during generation")
                    return@onError
                }
                logger.warn("Streaming advise failed: {}", error.message, error)
                session?.append(ChatStreamEvent.Error(error.message ?: "Unknown error"))
                generatingStatusPublisher.publishFor(user.userId)
            },
        )
        return emitter
    }

    /**
     * Runs one streaming advisory turn (an initial question or a resume answer) into a fresh emitter,
     * wiring every generation callback into the conversation's [GenerationSession]. Shared by [chat]
     * and [answer] so both speak the identical event protocol and session lifecycle.
     */
    private fun streamInto(
        user: PrivilegedUser,
        question: String,
        conversationId: String?,
        context: String?,
        parentMessageId: String?,
        modelResourceId: String,
    ): SseEmitter {
        val emitter = SseEmitter(STREAM_TIMEOUT_MS)
        // The session is created inside onConversationReady (the conversation id is only known then).
        // The callbacks below run on the generation thread, after that point, so the holder is set by
        // the time any of them (including the cancellation probe) reads it.
        var session: GenerationSession? = null
        emitter.onCompletion { session?.detach(emitter) }
        emitter.onTimeout { session?.detach(emitter) }
        emitter.onError { session?.detach(emitter) }

        advisoryService.adviseStreaming(
            userId = user.userId,
            question = question,
            conversationId = conversationId,
            context = context,
            parentMessageId = parentMessageId,
            modelResourceId = modelResourceId,
            cancellation = { session?.isCancelled() ?: false },
            onConversationReady = { id ->
                // Rejects with 409 if a generation for this conversation is already running.
                val newSession = generationRegistry.startOrReject(id, user.userId, emitter)
                session = newSession
                newSession.append(ChatStreamEvent.Conversation(id))
                // Notify the user's other tabs/devices that this conversation is now generating.
                generatingStatusPublisher.publishFor(user.userId)
            },
            onToken = { chunk ->
                session?.append(ChatStreamEvent.Token(chunk))
            },
            onThinking = { text ->
                session?.append(ChatStreamEvent.Thinking(text))
            },
            onToolStart = { name, args ->
                session?.append(ChatStreamEvent.Tool("start", name, args = args))
            },
            onToolEnd = { name, resultPreview ->
                session?.append(ChatStreamEvent.Tool("end", name, resultPreview = resultPreview))
            },
            onComplete = { id, metadata ->
                // append() marks the session terminal and completes the attached emitter.
                session?.append(ChatStreamEvent.Done(id, metadata, contextUsageView(id, modelResourceId)))
                generatingStatusPublisher.publishFor(user.userId)
            },
            onAsk = { ask ->
                session?.append(
                    ChatStreamEvent.Ask(ask.askId, ask.questions),
                )
            },
            onError = onError@{ error ->
                if (StoxioSystemExceptionHandler.isClientAbort(error)) {
                    logger.debug("Client disconnected during generation")
                    return@onError
                }
                logger.warn("Streaming advise failed: {}", error.message, error)
                session?.append(ChatStreamEvent.Error(error.message ?: "Unknown error"))
                generatingStatusPublisher.publishFor(user.userId)
            },
        )
        return emitter
    }

    /**
     * Reconnects to an in-progress (or just-finished) generation and replays the unseen tail before
     * continuing live. Used when the client navigated away or refreshed mid-answer. `Last-Event-ID`
     * (or the `lastEventId` query param) is the sequence of the last event the client already has; a
     * full-page refresh that kept nothing passes nothing, replaying the whole buffered turn. Returns
     * 204 when no session exists (already finished and swept), so the client falls back to the
     * persisted transcript.
     */
    @GetMapping("/advisor/conversations/{conversationId}/stream", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun resume(
        @PathVariable conversationId: String,
        @RequestHeader(name = "Last-Event-ID", required = false) lastEventIdHeader: String?,
        @RequestParam(name = "lastEventId", required = false) lastEventIdParam: String?,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): ResponseEntity<SseEmitter> {
        // Ownership check first, same not-found-on-not-owned policy as messages(): the registry is
        // keyed only by conversation id, so this prevents resuming another user's active stream.
        if (!conversationReader.isOwner(conversationId, user.userId)) {
            return ResponseEntity.notFound().build()
        }
        val session = generationRegistry.get(conversationId)
            ?: return ResponseEntity.noContent().build()
        val afterSeq = (lastEventIdHeader ?: lastEventIdParam)?.toLongOrNull() ?: -1L

        val emitter = SseEmitter(STREAM_TIMEOUT_MS)
        emitter.onCompletion { session.detach(emitter) }
        emitter.onTimeout { session.detach(emitter) }
        emitter.onError { session.detach(emitter) }
        session.attach(emitter, afterSeq)
        return ResponseEntity.ok(emitter)
    }

    /**
     * Stops an in-progress generation for the caller's conversation. Cancellation is cooperative: the
     * generation thread unwinds at its next streaming checkpoint, the turn is rolled back (soft-marked
     * aborted, kept for audit), and the client rolls the turn back in the UI.
     */
    @PostMapping("/advisor/conversations/{conversationId}/stop")
    fun stop(
        @PathVariable conversationId: String,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<Void> {
        if (!conversationReader.isOwner(conversationId, user.userId)) {
            return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        }
        generationRegistry.cancel(conversationId)
        generatingStatusPublisher.publishFor(user.userId)
        return HttpResponse.success(null)
    }

    /**
     * Lists the current user's conversations one page at a time, newest first.
     */
    @GetMapping("/advisor/conversations")
    fun conversations(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<Page<ConversationView>> {
        val result = conversationReader.listConversations(user.userId, PageRequest(page, size))
        val viewPage = Page(
            result.content.map { ConversationView(it.id, it.title, it.createdAt, it.updatedAt, it.pinned) },
            result.page,
            result.size,
            result.total,
        )
        return HttpResponse.success(viewPage)
    }

    /**
     * Returns the current estimated context occupancy after applying any active compaction summary.
     */
    @GetMapping("/advisor/conversations/{conversationId}/context-usage")
    fun contextUsage(
        @PathVariable conversationId: String,
        @RequestParam(required = false) modelResourceId: String?,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<ContextUsageView> {
        if (!conversationReader.isOwner(conversationId, user.userId)) {
            return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        }
        return HttpResponse.success(contextUsageView(conversationId, resolveModelResourceId(modelResourceId)))
    }

    /**
     * Returns enabled profiles and their context windows for model selection and usage display.
     */
    @GetMapping("/advisor/models")
    fun models(): HttpResponse<List<ModelProfileView>> {
        val profiles = aiModelProvider.listEnabled()
        return HttpResponse.success(profiles.map { ModelProfileView.from(it) })
    }

    /**
     * Updates a conversation's list-level attributes: rename (title) and/or pin (pinned). Only the
     * non-null fields of the request are applied. Ownership enforced as not-found on not-owned.
     */
    @PutMapping("/advisor/conversations/{conversationId}")
    fun updateConversation(
        @PathVariable conversationId: String,
        @RequestBody request: UpdateConversationRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<Void> {
        if (!conversationReader.isOwner(conversationId, user.userId)) {
            return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        }
        request.title?.let { conversationOrganizer.renameConversation(conversationId, it) }
        request.pinned?.let { conversationOrganizer.setPinned(conversationId, it) }
        return HttpResponse.success(null)
    }

    /**
     * Logically deletes a conversation (hidden from the list, kept for audit). Ownership enforced as
     * not-found on not-owned.
     */
    @DeleteMapping("/advisor/conversations/{conversationId}")
    fun deleteConversation(
        @PathVariable conversationId: String,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<Void> {
        if (!conversationReader.isOwner(conversationId, user.userId)) {
            return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        }
        conversationOrganizer.deleteConversation(conversationId)
        return HttpResponse.success(null)
    }

    /**
     * Switches the active branch of a conversation: makes the requested edit version the selected one
     * in its sibling group and re-materializes the active path. Returns the full ACTIVE tree (same
     * shape as [messages]) so the client can replace its state from the server's view rather than
     * trusting an optimistic local switch. Rejected while a generation is running, since switching the
     * active path would change the window under the in-flight turn.
     */
    @PostMapping("/advisor/conversations/{conversationId}/branch")
    fun switchBranch(
        @PathVariable conversationId: String,
        @Valid @RequestBody request: SwitchBranchRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<List<ChatMessageView>> {
        if (!conversationReader.isOwner(conversationId, user.userId)) {
            return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        }
        if (generationRegistry.get(conversationId)?.status == GenerationSession.Status.RUNNING) {
            return HttpResponse.of(StoxioErrorCode.ERROR_GENERATION_IN_PROGRESS)
        }
        return HttpResponse.success(toTreeView(conversationWriter.switchBranch(conversationId, request.messageId)))
    }

    /**
     * Returns the full ACTIVE message tree of one conversation (all branches), oldest first, each row
     * carrying its branch metadata so the client can rebuild the multi-version turns. Ownership is
     * enforced: a conversation the caller does not own is reported as not found, so the endpoint never
     * leaks another user's transcript and does not reveal whether the id exists.
     */
    @GetMapping("/advisor/conversations/{conversationId}/messages")
    fun messages(
        @PathVariable conversationId: String,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<List<ChatMessageView>> {
        if (!conversationReader.isOwner(conversationId, user.userId)) {
            return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        }
        return HttpResponse.success(toTreeView(conversationReader.listMessages(conversationId)))
    }

    /**
     * Returns captured directive snapshots for the caller's conversation as a flat list.
     */
    @GetMapping("/advisor/conversations/{conversationId}/snapshots")
    fun snapshots(
        @PathVariable conversationId: String,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<List<DirectiveSnapshotView>> {
        if (!conversationReader.isOwner(conversationId, user.userId)) {
            return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        }
        return HttpResponse.success(
            directiveSnapshotProvider.snapshots(conversationId).map { DirectiveSnapshotView.from(it) },
        )
    }

    /**
     * Maps a conversation's ACTIVE messages to views. [ChatMessageView.onActivePath] comes straight
     * from the domain model, which derives it from the window flag the branch logic keeps equal to
     * "ACTIVE and on the active path".
     */
    private fun toTreeView(messages: List<ChatMessage>): List<ChatMessageView> {
        val internalIds = messages
            .filter { InternalContextBlocks.isContextSnapshot(it) }
            .map { it.id }
            .toSet()
        return messages
            .filterNot { it.id in internalIds }
            .map {
                ChatMessageView(
                    id = it.id,
                    conversationId = it.conversationId,
                    role = it.role,
                    content = visibleContent(it.content),
                    createdAt = it.createdAt,
                    parentId = visibleParentId(it.parentId, internalIds),
                    activeChildId = it.activeChildId,
                    onActivePath = it.onActivePath,
                    usage = it.metadata,
                )
            }
    }

    private fun visibleParentId(parentId: String?, internalIds: Set<String>): String? {
        if (parentId == null) {
            return null
        }
        if (parentId in internalIds) {
            return null
        }
        return parentId
    }

    private fun visibleContent(content: ChatMessageContent): ChatMessageContent =
        ChatMessageContent(content.blocks.filterNot { it.type == ContentBlockType.MODEL_CONTEXT })

    private fun contextUsageView(conversationId: String, modelResourceId: String): ContextUsageView =
        ContextUsageView(contextUsageEstimator.estimate(conversationId, modelResourceId))

    private fun resolveModelResourceId(modelResourceId: String?): String {
        if (!modelResourceId.isNullOrBlank()) {
            return aiModelProvider.requireEnabled(modelResourceId).resourceId
        }
        return aiModelProvider.defaultEnabled()
            ?.resourceId
            ?: throw IllegalStateException("No enabled default AI model is configured.")
    }

    companion object {
        private val logger = LoggerFactory.getLogger(AdvisorController::class.java)

        /**
         * Emitter timeout, set above the model timeout (3 min) plus tool-execution overhead so the
         * stream is not reaped while the backend is still legitimately generating an answer.
         */
        private const val STREAM_TIMEOUT_MS = 300_000L
    }
}
