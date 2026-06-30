package com.lamprism.stoxio.agent.service

import com.lamprism.stoxio.agent.context.InternalContextBlocks
import com.lamprism.stoxio.agent.config.DynamicChatModel
import com.lamprism.stoxio.agent.history.ChatMessageRole
import com.lamprism.stoxio.agent.history.TextContentBlock
import com.lamprism.stoxio.agent.history.persistence.ChatMessageEntity
import com.lamprism.stoxio.agent.history.persistence.ChatMessageRepository
import com.lamprism.stoxio.agent.history.persistence.ConversationSummaryEntity
import com.lamprism.stoxio.agent.history.persistence.ConversationSummaryRepository
import com.lamprism.stoxio.agent.memory.CompactionTuning
import com.lamprism.stoxio.agent.memory.DatabaseChatMemoryStore
import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.model.AiModelTier
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Default [ConversationCompactor]. Compaction is token-driven: when a conversation's current context
 * occupancy exceeds a fraction of the configured context window, the earlier messages are folded into
 * one summary; [DatabaseChatMemoryStore] then projects that summary over the covered prefix when
 * building the model context, so token usage stays bounded while the full transcript is preserved.
 *
 * The summary lives in its own table and is keyed to the active path by an anchor message plus a hash
 * of the covered prefix's ids (see [pathHash]): if the active path changes (branch switch or abort)
 * the hash no longer matches and the summary is ignored. Invalidation is therefore lazy and
 * self-checking on the read path, while [invalidateIfStale] only nudges the cache.
 *
 * @author RollW
 */
@Service
open class ConversationCompactorImpl(
    private val chatMessageRepository: ChatMessageRepository,
    private val summaryRepository: ConversationSummaryRepository,
    private val chatMemoryStore: DatabaseChatMemoryStore,
    private val aiModelProvider: AiModelProvider,
    private val contextUsageProvider: ConversationContextUsageProvider,
    @param:Qualifier("agentBackgroundExecutor") private val executor: ExecutorService,
) : ConversationCompactor {

    // Guards against two concurrent compactions of the same conversation producing two ACTIVE rows.
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    private val summaryModels = AiModelTier.entries.associateWith { DynamicChatModel(aiModelProvider, it) }

    override fun maybeCompactAsync(conversationId: String, tier: AiModelTier) {
        executor.submit {
            runCatching { compact(conversationId, tier, hardLimit = false) }
                .onFailure { logger.warn("Compaction failed for {}: {}", conversationId, it.message) }
        }
    }

    override fun compactNowIfOverHardLimit(conversationId: String, tier: AiModelTier): Boolean =
        runCatching { compact(conversationId, tier, hardLimit = true) }
            .onFailure { logger.warn("Blocking compaction failed for {}: {}", conversationId, it.message) }
            .getOrDefault(false)

    /**
     * Runs compaction if the measured context tokens exceed the soft (async) or hard (blocking)
     * fraction of the context window. Returns true only when a summary was actually written. Returns
     * false without doing work when under threshold, when token data is insufficient, or when another
     * compaction for this conversation is already running.
     */
    private fun compact(conversationId: String, tier: AiModelTier, hardLimit: Boolean): Boolean {
        if (!inFlight.add(conversationId)) {
            return false
        }
        try {
            val window = chatMessageRepository.findWindow(conversationId)
            val used = contextUsageProvider.estimate(conversationId, tier)
                ?: lastInputTokens(window)
                ?: return false
            val contextWindow = aiModelProvider.listForTier(tier)
                ?.contextWindow
                ?: DEFAULT_CONTEXT_WINDOW
            val ratio = if (hardLimit) CompactionTuning.HARD_TRIGGER_RATIO else CompactionTuning.SOFT_TRIGGER_RATIO
            if (used < contextWindow * ratio) {
                return false
            }
            val keepTokens = (contextWindow * CompactionTuning.KEEP_RECENT_RATIO).toInt()
            val anchorIndex = chooseAnchorIndexByTokens(window, keepTokens)
                ?: chooseAnchorIndexFallback(window)
                ?: return false
            val covered = window.subList(0, anchorIndex + 1)
            if (covered.size < CompactionTuning.MIN_COVERED) {
                return false
            }
            val anchor = window[anchorIndex]
            val existing = summaryRepository.findActive(conversationId)
            val summaryText = summarize(tier, renderTranscript(covered), existing?.summaryText)
            if (summaryText.isBlank()) {
                return false
            }
            val hash = pathHash(covered.map { it.resourceId })
            persist(conversationId, summaryText, anchor.resourceId, hash, covered.size)
            chatMemoryStore.evict(conversationId)
            return true
        } finally {
            inFlight.remove(conversationId)
        }
    }

    /**
     * Fallback for providers or environments where local token estimation is unavailable.
     */
    private fun lastInputTokens(window: List<ChatMessageEntity>): Int? =
        window.lastOrNull { it.role == ChatMessageRole.ASSISTANT }
            ?.metadata
            ?.inputTokens

    // markAllStale + save run within their own repository transactions; the two-step replace is
    // idempotent under the per-conversation inFlight guard, so a wrapping transaction is unnecessary
    // (and would not apply here anyway: this is a self-invoked call from the same bean).
    private fun persist(
        conversationId: String,
        summaryText: String,
        anchorId: String,
        hash: String,
        coveredCount: Int,
    ) {
        summaryRepository.markAllStale(conversationId)
        summaryRepository.save(
            ConversationSummaryEntity.create(
                conversationId = conversationId,
                summaryText = summaryText,
                anchorMessageId = anchorId,
                coveredPathHash = hash,
                coveredCount = coveredCount,
                model = null,
            )
        )
    }

    @Transactional
    override fun invalidateIfStale(conversationId: String) {
        val summary = summaryRepository.findActive(conversationId) ?: return
        val window = chatMessageRepository.findWindow(conversationId)
        val anchorIndex = window.indexOfFirst { it.resourceId == summary.anchorMessageId }
        val stillValid = anchorIndex >= 0 &&
                pathHash(window.subList(0, anchorIndex + 1).map { it.resourceId }) == summary.coveredPathHash
        if (!stillValid) {
            summaryRepository.markAllStale(conversationId)
            chatMemoryStore.evict(conversationId)
        }
    }

    /**
     * Chooses the anchor (last covered message) so the retained tail holds roughly [keepTokens] of
     * recent context. Per-message tokens are not stored; only assistant rows carry per-turn input
     * usage. So per-turn growth is estimated from the difference between adjacent assistant rows'
     * input tokens, accumulated from the newest turn backwards until [keepTokens] is
     * reached. The anchor is the assistant row just before that point (the tail then begins on a user
     * row). Returns null when there are too few token-bearing assistant rows to estimate, when the
     * whole window fits within [keepTokens], or when the covered prefix would exceed the message-count
     * backstop (so the projected "summary + tail" stays under MAX_WINDOW_MESSAGES).
     */
    private fun chooseAnchorIndexByTokens(window: List<ChatMessageEntity>, keepTokens: Int): Int? {
        val assistantIndices = window.indices.filter {
            window[it].role == ChatMessageRole.ASSISTANT &&
                    inputTokensAt(window, it) != null &&
                    !isPinnedPrefix(window[it])
        }
        if (assistantIndices.size < 2) {
            return null
        }
        var keptApprox = 0
        var i = assistantIndices.size - 1
        while (i > 0) {
            val current = inputTokensAt(window, assistantIndices[i]) ?: return null
            val previous = inputTokensAt(window, assistantIndices[i - 1]) ?: return null
            val delta = (current - previous)
                .coerceAtLeast(0)
            keptApprox += delta
            if (keptApprox >= keepTokens) {
                break
            }
            i--
        }
        if (i <= 0) {
            return null
        }
        val anchorIndex = assistantIndices[i - 1]
        // Keep the projected "summary + tail" under the message-count backstop even if a token-light
        // tail spans many rows: cap how few rows may remain covered.
        if (window.size - (anchorIndex + 1) > CompactionTuning.MAX_WINDOW_MESSAGES - 1) {
            return null
        }
        return anchorIndex
    }

    private fun inputTokensAt(window: List<ChatMessageEntity>, index: Int): Int? =
        window[index].metadata?.inputTokens

    /**
     * Fallback anchor when per-turn token deltas are unavailable: keep the most recent
     * [CompactionTuning.FALLBACK_KEEP_TURNS] turns (counted as user+assistant rows) verbatim and
     * anchor on the nearest earlier assistant row. Returns null if no such boundary exists.
     */
    private fun chooseAnchorIndexFallback(window: List<ChatMessageEntity>): Int? {
        val target = window.size - CompactionTuning.FALLBACK_KEEP_TURNS * 2 - 1
        if (target < 0) {
            return null
        }
        for (i in target downTo 0) {
            if (window[i].role == ChatMessageRole.ASSISTANT && !isPinnedPrefix(window[i])) {
                return i
            }
        }
        return null
    }

    private fun summarize(
        tier: AiModelTier,
        transcript: String,
        existing: String?,
    ): String {
        val prompt = buildString {
            append(SUMMARY_INSTRUCTION)
            if (!existing.isNullOrBlank()) {
                append("\n\nExisting summary (merge new content into it, keeping its key facts):\n")
                append(existing)
            }
            append("\n\nConversation to summarize:\n")
            append(transcript)
        }
        return summaryModels[tier]!!.chat(prompt).trim()
    }

    /** Renders covered rows as a plain User/Assistant transcript for the summarizer. */
    private fun renderTranscript(rows: List<ChatMessageEntity>): String =
        rows.filterNot { isPinnedPrefix(it) }.joinToString("\n\n") { row ->
            val speaker = if (row.role == ChatMessageRole.USER) "User" else "Assistant"
            val text = row.content.blocks
                .filterIsInstance<TextContentBlock>()
                .filter { it.text.isNotBlank() }
                .joinToString("") { it.text }
            "$speaker:\n$text"
        }

    private fun isPinnedPrefix(row: ChatMessageEntity): Boolean =
        InternalContextBlocks.isContextSnapshot(row.toMessage())

    /** Stable hash of the covered prefix's ordered ids, so a changed active path invalidates the summary. */
    private fun pathHash(ids: List<String>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(ids.joinToString("|").toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(64)
    }

    companion object {
        private val logger = LoggerFactory.getLogger(ConversationCompactorImpl::class.java)

        // Falls back when no FREE-tier catalog row exists yet.
        private const val DEFAULT_CONTEXT_WINDOW = 128000

        private const val SUMMARY_INSTRUCTION =
            "You are a conversation summarizer. Compress the following investment-advisory conversation " +
                    "into a concise summary that preserves: the user's key goals and preferences, the " +
                    "instruments and conclusions discussed, agreements reached, and open questions. Reply " +
                    "in the same language the conversation used. Output only the summary text, with no " +
                    "heading or explanation."
    }
}
