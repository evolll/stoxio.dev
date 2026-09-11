package com.lamprism.stoxio.agent.runtime

import com.lamprism.stoxio.agent.config.DynamicAdvisorFactory
import com.lamprism.stoxio.agent.credit.AiCreditInsufficientException
import com.lamprism.stoxio.agent.credit.AiCreditInvocationSource
import com.lamprism.stoxio.agent.credit.AiCreditRequest
import com.lamprism.stoxio.agent.credit.AiCreditRequestAccounting
import com.lamprism.stoxio.agent.credit.AiCreditReservation
import com.lamprism.stoxio.agent.history.ChatMessageContent
import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import com.lamprism.stoxio.agent.history.ChatMessageStatus
import com.lamprism.stoxio.agent.history.ContentBlock
import com.lamprism.stoxio.agent.history.ContentBlocks
import com.lamprism.stoxio.agent.history.ConversationWriter
import com.lamprism.stoxio.agent.memory.DatabaseChatMemoryStore
import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.service.GenerationCancelledException
import com.lamprism.stoxio.common.id.IdentifierGenerator
import dev.langchain4j.agent.tool.ReturnBehavior
import dev.langchain4j.agent.tool.ToolExecutionRequest
import dev.langchain4j.data.message.AiMessage
import dev.langchain4j.invocation.InvocationContext
import dev.langchain4j.model.chat.StreamingChatModel
import dev.langchain4j.model.chat.request.ChatRequest
import dev.langchain4j.model.chat.response.ChatResponse
import dev.langchain4j.model.chat.response.PartialThinking
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler
import dev.langchain4j.model.output.TokenUsage
import dev.langchain4j.service.tool.ToolErrorHandlerResult
import dev.langchain4j.service.tool.ToolExecutionResult
import dev.langchain4j.service.tool.ToolService
import org.springframework.stereotype.Component

/**
 * LangChain4j-compatible streaming runtime for the interactive advisor.
 *
 * @author RollW
 */
@Component
class AdvisorRuntime internal constructor(
    private val advisorFactory: DynamicAdvisorFactory,
    private val aiModelProvider: AiModelProvider,
    private val creditAccounting: AiCreditRequestAccounting,
    private val identifierGenerator: IdentifierGenerator,
    private val requestContextBuilder: AdvisorRequestContextBuilder,
    pauseHandlers: List<ToolPauseHandler>,
    private val conversationWriter: ConversationWriter,
    private val chatMemoryStore: DatabaseChatMemoryStore,
) {

    private val pauseHandlers = pauseHandlers.associateBy { it.toolName }

    fun run(
        userId: Long,
        conversationId: String,
        parentUserMessageId: String?,
        userMessageOverride: String? = null,
        modelResourceId: String,
        invocationSource: AiCreditInvocationSource,
        callbacks: AdvisorRunCallbacks,
        headless: Boolean = false,
    ) {
        val configuration = aiModelProvider.resolve(modelResourceId)
            ?: throw IllegalArgumentException("AI model '$modelResourceId' is not available.")
        val model = advisorFactory.streamingModel(configuration)
        val state = AdvisorRunState(
            userId = userId,
            invocationId = identifierGenerator.nextId(),
            invocationSource = invocationSource,
            modelResourceId = modelResourceId,
            modelConfiguration = configuration,
            parentUserMessageId = parentUserMessageId,
            userMessageOverride = userMessageOverride,
            headless = headless,
            assistantStarted = parentUserMessageId == null,
        )
        requestNext(conversationId, model, state, callbacks)
    }

    private fun requestNext(
        conversationId: String,
        model: StreamingChatModel,
        state: AdvisorRunState,
        callbacks: AdvisorRunCallbacks,
    ) {
        if (callbacks.cancellation()) {
            handleCancellation(conversationId, state, emptyList(), callbacks)
            return
        }
        val context = if (state.headless) {
            requestContextBuilder.buildHeadless(conversationId, state.userMessageOverride)
        } else {
            requestContextBuilder.build(conversationId, state.userMessageOverride)
        }
        val request = ChatRequest.builder()
            .messages(context.messages)
            .toolSpecifications(context.tools.specifications)
            .build()
        val reservation = try {
            reserve(state)
        } catch (error: AiCreditInsufficientException) {
            callbacks.onError(error)
            return
        } catch (error: RuntimeException) {
            callbacks.onError(error)
            return
        }
        state.currentReservation = reservation
        val partialText = StringBuilder()
        val partialThinkingBuffer = StringBuilder()
        val handler = object : StreamingChatResponseHandler {
            override fun onPartialResponse(partialResponse: String) {
                if (callbacks.cancellation()) {
                    return
                }
                partialText.append(partialResponse)
                state.answerText.append(partialResponse)
                callbacks.onToken(partialResponse)
            }

            override fun onPartialThinking(partialThinking: PartialThinking) {
                if (callbacks.cancellation()) {
                    return
                }
                val text = partialThinking.text()
                partialThinkingBuffer.append(text)
                callbacks.onThinking(text)
            }

            override fun onCompleteResponse(completeResponse: ChatResponse) {
                val partialBlocks = partialBlocks(partialThinkingBuffer.toString(), partialText.toString())
                state.currentResponseBlocksPersisted = false
                runCatching {
                    settle(state, completeResponse)
                    handleCompleteResponse(
                        conversationId = conversationId,
                        model = model,
                        state = state,
                        callbacks = callbacks,
                        completeResponse = completeResponse,
                        partialBlocks = partialBlocks,
                        toolSnapshot = context.tools,
                    )
                }.onFailure { error -> handleCompletionFailure(conversationId, state, partialBlocks, error, callbacks) }
            }

            override fun onError(error: Throwable) {
                release(state)
                handleError(
                    conversationId,
                    state,
                    partialBlocks(partialThinkingBuffer.toString(), partialText.toString()),
                    error,
                    callbacks,
                )
            }
        }
        runCatching { model.chat(request, handler) }
            .onFailure { error ->
                release(state)
                handleError(
                    conversationId,
                    state,
                    partialBlocks(partialThinkingBuffer.toString(), partialText.toString()),
                    error,
                    callbacks,
                )
            }
    }

    private fun handleCompleteResponse(
        conversationId: String,
        model: StreamingChatModel,
        state: AdvisorRunState,
        callbacks: AdvisorRunCallbacks,
        completeResponse: ChatResponse,
        partialBlocks: List<ContentBlock>,
        toolSnapshot: AdvisorToolSnapshot,
    ) {
        state.tokenUsage = TokenUsage.sum(state.tokenUsage, completeResponse.tokenUsage())
        if (callbacks.cancellation()) {
            handleCancellation(conversationId, state, partialBlocks, callbacks)
            return
        }

        val aiMessage = completeResponse.aiMessage()
        if (handlePauseRequest(conversationId, model, state, callbacks, aiMessage)) {
            return
        }

        val metadata = metadata(state)
        if (!aiMessage.hasToolExecutionRequests()) {
            completeFinalResponse(conversationId, state, callbacks, aiMessage, metadata)
            return
        }

        continueWithTools(conversationId, model, state, callbacks, aiMessage, metadata, toolSnapshot)
    }

    private fun handleCompletionFailure(
        conversationId: String,
        state: AdvisorRunState,
        partialBlocks: List<ContentBlock>,
        error: Throwable,
        callbacks: AdvisorRunCallbacks,
    ) {
        release(state)
        if (error is GenerationCancelledException || callbacks.cancellation()) {
            handleCancellation(conversationId, state, emptyList(), callbacks)
            return
        }
        val blocks = if (state.currentResponseBlocksPersisted) emptyList() else partialBlocks
        handleError(conversationId, state, blocks, error, callbacks)
    }

    private fun handlePauseRequest(
        conversationId: String,
        model: StreamingChatModel,
        state: AdvisorRunState,
        callbacks: AdvisorRunCallbacks,
        aiMessage: AiMessage,
    ): Boolean {
        val request = findPauseRequest(aiMessage) ?: return false
        val pauseResult = runCatching { createPause(request) }
        if (pauseResult.isSuccess) {
            pauseForTool(conversationId, state, aiMessage, pauseResult.getOrThrow(), callbacks)
            return true
        }
        continueAfterPauseError(
            conversationId,
            model,
            state,
            callbacks,
            aiMessage,
            request,
            pauseResult.errorOrFallback()
        )
        return true
    }

    private fun continueAfterPauseError(
        conversationId: String,
        model: StreamingChatModel,
        state: AdvisorRunState,
        callbacks: AdvisorRunCallbacks,
        aiMessage: AiMessage,
        request: ToolExecutionRequest,
        error: Throwable,
    ) {
        persistBlocks(conversationId, state, blocksOf(aiMessage, request, request.arguments()), null)
        state.currentResponseBlocksPersisted = true
        persistBlocks(conversationId, state, listOf(errorToolResult(request, error)), null)
        chatMemoryStore.evict(conversationId)
        requestNext(conversationId, model, state, callbacks)
    }

    private fun completeFinalResponse(
        conversationId: String,
        state: AdvisorRunState,
        callbacks: AdvisorRunCallbacks,
        aiMessage: AiMessage,
        metadata: ChatMessageMetadata,
    ) {
        persistBlocks(conversationId, state, blocksOf(aiMessage), metadata)
        state.currentResponseBlocksPersisted = true
        chatMemoryStore.evict(conversationId)
        callbacks.onComplete(metadata, state.answerText.toString())
    }

    private fun continueWithTools(
        conversationId: String,
        model: StreamingChatModel,
        state: AdvisorRunState,
        callbacks: AdvisorRunCallbacks,
        aiMessage: AiMessage,
        metadata: ChatMessageMetadata,
        toolSnapshot: AdvisorToolSnapshot,
    ) {
        persistBlocks(conversationId, state, blocksOf(aiMessage), metadata)
        state.currentResponseBlocksPersisted = true
        val execution = executeTools(
            conversationId,
            state,
            aiMessage.toolExecutionRequests(),
            callbacks,
            toolSnapshot,
        )
        chatMemoryStore.evict(conversationId)

        if (ToolService.shouldReturnImmediately(execution.anyToolErrored, execution.returnBehaviors)) {
            persistBlocks(conversationId, state, emptyList(), metadata)
            callbacks.onComplete(metadata, state.answerText.toString())
            return
        }
        requestNext(conversationId, model, state, callbacks)
    }

    private fun Result<AdvisorRunPause>.errorOrFallback(): Throwable =
        exceptionOrNull() ?: IllegalStateException("Pause handler failed without an exception.")

    private fun errorToolResult(request: ToolExecutionRequest, error: Throwable): ContentBlock =
        ContentBlocks.toolResult(
            request.id(),
            request.name(),
            error.message ?: error.javaClass.name,
            true,
        )

    private fun findPauseRequest(aiMessage: AiMessage): ToolExecutionRequest? {
        for (request in aiMessage.toolExecutionRequests()) {
            if (pauseHandlers.containsKey(request.name())) {
                return request
            }
        }
        return null
    }

    private fun createPause(request: ToolExecutionRequest): AdvisorRunPause =
        pauseHandlers[request.name()]?.pause(request)
            ?: throw IllegalStateException("No pause handler for tool '${request.name()}'.")

    private fun pauseForTool(
        conversationId: String,
        state: AdvisorRunState,
        aiMessage: AiMessage,
        pause: AdvisorRunPause,
        callbacks: AdvisorRunCallbacks,
    ) {
        val blocks = blocksOf(aiMessage, pause.toolRequest, pause.toolArguments)
        persistBlocks(conversationId, state, blocks, null)
        state.currentResponseBlocksPersisted = true
        chatMemoryStore.evict(conversationId)
        callbacks.onPause(pause)
    }

    private fun executeTools(
        conversationId: String,
        state: AdvisorRunState,
        requests: List<ToolExecutionRequest>,
        callbacks: AdvisorRunCallbacks,
        toolSnapshot: AdvisorToolSnapshot,
    ): AdvisorToolExecutionBatch {
        val returnBehaviors = mutableListOf<ReturnBehavior>()
        var anyToolErrored = false
        val invocationContext = InvocationContext.builder()
            .chatMemoryId(conversationId)
            .build<InvocationContext>()
        for (request in requests) {
            if (callbacks.cancellation()) {
                throw GenerationCancelledException()
            }
            callbacks.onToolStart(request.name(), request.arguments())
            val result = executeTool(request, invocationContext, toolSnapshot)
            val resultText = result.resultText()
            persistBlocks(
                conversationId,
                state,
                listOf(ContentBlocks.toolResult(request.id(), request.name(), resultText, result.isError)),
                null,
            )
            callbacks.onToolEnd(request.name(), truncatePreview(resultText))
            anyToolErrored = anyToolErrored || result.isError
            returnBehaviors.add(toolSnapshot.returnBehavior(request.name()))
        }
        return AdvisorToolExecutionBatch(anyToolErrored, returnBehaviors)
    }

    private fun executeTool(
        request: ToolExecutionRequest,
        invocationContext: InvocationContext,
        toolSnapshot: AdvisorToolSnapshot,
    ): ToolExecutionResult {
        val executor = toolSnapshot.executor(request.name())
            ?: return ToolExecutionResult.builder()
                .isError(true)
                .resultText("Tool '${request.name()}' is not configured.")
                .build()
        return ToolService.executeWithErrorHandling(
            request,
            executor,
            invocationContext,
            { error, _ ->
                ToolErrorHandlerResult.text(error.message ?: error.javaClass.name)
            },
            { error, _ ->
                ToolErrorHandlerResult.text(error.message ?: error.javaClass.name)
            },
        )
    }

    private fun persistBlocks(
        conversationId: String,
        state: AdvisorRunState,
        blocks: List<ContentBlock>,
        metadata: ChatMessageMetadata?,
    ) {
        val effectiveMetadata = metadata ?: metadata(state)
        if (!state.assistantStarted) {
            val parentId = state.parentUserMessageId
                ?: throw IllegalStateException("Cannot create an assistant message without a parent user message.")
            conversationWriter.appendAssistant(
                conversationId,
                parentId,
                ChatMessageContent.assistantBlocks(blocks),
                effectiveMetadata,
            )
            state.assistantStarted = true
            return
        }
        conversationWriter.appendAssistantBlocks(conversationId, blocks, effectiveMetadata)
    }

    private fun handleCancellation(
        conversationId: String,
        state: AdvisorRunState,
        partialBlocks: List<ContentBlock>,
        callbacks: AdvisorRunCallbacks,
    ) {
        val parentUserMessageId = state.parentUserMessageId
        if (!state.assistantStarted && parentUserMessageId != null) {
            if (partialBlocks.isNotEmpty()) {
                conversationWriter.appendAssistant(
                    conversationId,
                    parentUserMessageId,
                    ChatMessageContent.assistantBlocks(partialBlocks),
                    metadata(state, incomplete = true),
                    ChatMessageStatus.ABORTED,
                )
            }
            conversationWriter.markAborted(listOf(parentUserMessageId))
        } else if (partialBlocks.isNotEmpty()) {
            conversationWriter.appendAssistantBlocks(
                conversationId,
                partialBlocks,
                metadata(state, incomplete = true),
            )
        }
        chatMemoryStore.evict(conversationId)
        callbacks.onComplete(null, state.answerText.toString())
    }

    private fun handleError(
        conversationId: String,
        state: AdvisorRunState,
        partialBlocks: List<ContentBlock>,
        error: Throwable,
        callbacks: AdvisorRunCallbacks,
    ) {
        if (partialBlocks.isNotEmpty()) {
            if (!state.assistantStarted && state.parentUserMessageId != null) {
                conversationWriter.appendAssistant(
                    conversationId,
                    state.parentUserMessageId,
                    ChatMessageContent.assistantBlocks(partialBlocks),
                    metadata(state, incomplete = true),
                )
                state.assistantStarted = true
            } else if (state.assistantStarted) {
                conversationWriter.appendAssistantBlocks(
                    conversationId,
                    partialBlocks,
                    metadata(state, incomplete = true),
                )
            }
        }
        chatMemoryStore.evict(conversationId)
        callbacks.onError(error)
    }

    private fun blocksOf(aiMessage: AiMessage): List<ContentBlock> =
        blocksOf(aiMessage, null, null)

    private fun blocksOf(
        aiMessage: AiMessage,
        pauseRequest: ToolExecutionRequest?,
        pauseArguments: String?,
    ): List<ContentBlock> {
        val blocks = mutableListOf<ContentBlock>()
        val thinking = aiMessage.thinking()
        if (!thinking.isNullOrEmpty()) {
            blocks.add(ContentBlocks.thinking(thinking))
        }
        val text = aiMessage.text()
        if (!text.isNullOrEmpty()) {
            blocks.add(ContentBlocks.text(text))
        }
        val requests = if (pauseRequest == null) aiMessage.toolExecutionRequests() else listOf(pauseRequest)
        for (request in requests) {
            val arguments =
                if (request == pauseRequest && pauseArguments != null) pauseArguments else request.arguments()
            blocks.add(ContentBlocks.toolCall(request.id(), request.name(), arguments))
        }
        return blocks
    }

    private fun partialBlocks(thinking: String, text: String): List<ContentBlock> {
        val blocks = mutableListOf<ContentBlock>()
        if (thinking.isNotEmpty()) {
            blocks.add(ContentBlocks.thinking(thinking))
        }
        if (text.isNotEmpty()) {
            blocks.add(ContentBlocks.text(text))
        }
        return blocks
    }

    private fun metadata(
        state: AdvisorRunState,
        tokenUsage: TokenUsage? = state.tokenUsage,
        incomplete: Boolean? = null,
    ): ChatMessageMetadata =
        ChatMessageMetadata(
            modelResourceId = state.modelResourceId,
            inputTokens = tokenUsage?.inputTokenCount(),
            outputTokens = tokenUsage?.outputTokenCount(),
            totalTokens = tokenUsage?.totalTokenCount(),
            incomplete = incomplete,
        )

    private fun truncatePreview(result: String): String =
        if (result.length <= PREVIEW_MAX_LENGTH) result else result.take(PREVIEW_MAX_LENGTH)

    private fun reserve(state: AdvisorRunState): AiCreditReservation? {
        state.requestSequence += 1
        val execution = state.modelConfiguration.execution
        val pricing = state.modelConfiguration.pricing
        val maximumInputTokens = execution.contextWindow - execution.maximumOutputTokens
        val request = AiCreditRequest(
            userId = state.userId,
            invocationId = state.invocationId,
            requestSequence = state.requestSequence,
            source = state.invocationSource,
            modelResourceId = state.modelResourceId,
            maximumInputTokens = maximumInputTokens,
            maximumOutputTokens = execution.maximumOutputTokens,
            inputCreditMicrosPer1k = pricing.inputCreditMicrosPer1k,
            outputCreditMicrosPer1k = pricing.outputCreditMicrosPer1k,
        )
        return creditAccounting.reserve(request)
    }

    private fun settle(state: AdvisorRunState, completeResponse: ChatResponse) {
        val reservation = state.currentReservation ?: return
        state.currentReservation = null
        val usage = completeResponse.tokenUsage()
        val inputTokens = usage?.inputTokenCount()
        val outputTokens = usage?.outputTokenCount()
        if (inputTokens == null || outputTokens == null) {
            creditAccounting.release(reservation)
            return
        }
        creditAccounting.settle(reservation, inputTokens.toLong(), outputTokens.toLong())
    }

    private fun release(state: AdvisorRunState) {
        val reservation = state.currentReservation ?: return
        state.currentReservation = null
        creditAccounting.release(reservation)
    }

    companion object {

        private const val PREVIEW_MAX_LENGTH = 500
    }
}
