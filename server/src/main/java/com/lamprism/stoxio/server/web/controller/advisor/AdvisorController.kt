package com.lamprism.stoxio.server.web.controller.advisor

import com.lamprism.stoxio.agent.history.ConversationHistory
import com.lamprism.stoxio.agent.service.AdvisoryService
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.security.authorization.PrivilegedUser
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.advisor.model.ChatMessageView
import com.lamprism.stoxio.server.web.controller.advisor.model.ChatRequest
import com.lamprism.stoxio.server.web.controller.advisor.model.ChatStreamEvent
import com.lamprism.stoxio.server.web.controller.advisor.model.ConversationView
import jakarta.validation.Valid
import org.slf4j.LoggerFactory
import org.springframework.http.MediaType
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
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
    private val objectMapper: ObjectMapper,
    private val conversationHistory: ConversationHistory,
) {

    /**
     * Streams an investment answer as SSE. Every data line is a [ChatStreamEvent] JSON object
     * discriminated by the "type" field.
     */
    @PostMapping("/advisor/chat", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun chat(
        @Valid @RequestBody request: ChatRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): SseEmitter {
        val emitter = SseEmitter(120_000L)
        advisoryService.adviseStreaming(
            userId = user.userId,
            question = request.question,
            conversationId = request.conversationId,
            context = request.context,
            onToken = { chunk ->
                emit(emitter, ChatStreamEvent.Token(chunk))
            },
            onThinking = { text ->
                emit(emitter, ChatStreamEvent.Thinking(text))
            },
            onToolStart = { name, args ->
                emit(emitter, ChatStreamEvent.Tool("start", name, args = args))
            },
            onToolEnd = { name, resultPreview ->
                emit(emitter, ChatStreamEvent.Tool("end", name, resultPreview = resultPreview))
            },
            onComplete = { conversationId, metadata ->
                emit(emitter, ChatStreamEvent.Done(conversationId, metadata))
                emitter.complete()
            },
            onError = { error ->
                logger.warn("Streaming advise failed: {}", error.message, error)
                emit(emitter, ChatStreamEvent.Error(error.message ?: "Unknown error"))
                emitter.completeWithError(error)
            },
        )
        return emitter
    }

    private fun emit(emitter: SseEmitter, event: ChatStreamEvent) {
        runCatching {
            emitter.send(
                SseEmitter.event().data(objectMapper.writeValueAsString(event), MediaType.APPLICATION_JSON),
            )
        }.onFailure { logger.debug("SSE send failed, client likely disconnected") }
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
        val result = conversationHistory.listConversations(user.userId, PageRequest(page, size))
        val viewPage = Page(
            result.content.map { ConversationView(it.id, it.title, it.createdAt) },
            result.page,
            result.size,
            result.total,
        )
        return HttpResponse.success(viewPage)
    }

    /**
     * Returns the transcript of one conversation, oldest first. Ownership is enforced: a conversation
     * the caller does not own is reported as not found, so the endpoint never leaks another user's
     * transcript and does not reveal whether the id exists.
     */
    @GetMapping("/advisor/conversations/{id}/messages")
    fun messages(
        @PathVariable id: String,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<List<ChatMessageView>> {
        if (!conversationHistory.isOwner(id, user.userId)) {
            return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        }
        return HttpResponse.success(
            conversationHistory.listMessages(id).map {
                ChatMessageView(it.id, it.conversationId, it.role, it.content, it.createdAt)
            }
        )
    }

    companion object {
        private val logger = LoggerFactory.getLogger(AdvisorController::class.java)
    }
}
