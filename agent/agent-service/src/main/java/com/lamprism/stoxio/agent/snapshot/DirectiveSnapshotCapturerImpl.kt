package com.lamprism.stoxio.agent.snapshot

import com.lamprism.stoxio.agent.history.ChatMessage
import com.lamprism.stoxio.agent.history.ConversationUserResolver
import com.lamprism.stoxio.agent.history.TextContentBlock
import com.lamprism.stoxio.agent.snapshot.persistence.DirectiveSnapshotEntity
import com.lamprism.stoxio.agent.snapshot.persistence.DirectiveSnapshotRepository
import java.security.MessageDigest
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Captures snapshot rows from a terminal assistant message.
 *
 * @author RollW
 */
@Component
class DirectiveSnapshotCapturerImpl(
    private val parser: DirectiveBlockParser,
    private val fetchers: List<DirectiveSnapshotFetcher>,
    private val repository: DirectiveSnapshotRepository,
    private val conversationUserResolver: ConversationUserResolver,
) : DirectiveSnapshotCapturer {

    private val logger = LoggerFactory.getLogger(DirectiveSnapshotCapturerImpl::class.java)

    @Transactional
    override fun capture(message: ChatMessage) {
        val userId = conversationUserResolver.resolveUserId(message.conversationId) ?: return
        val text = assistantText(message)
        val fetcherByType = fetchers.flatMap { fetcher ->
            fetcher.cardTypes.map { type -> type to fetcher }
        }.toMap()
        val snapshots = parser.parse(text).mapNotNull { occurrence ->
            val fetcher = fetcherByType[occurrence.cardType] ?: return@mapNotNull null
            val snapshot = runCatching { fetcher.fetch(userId, occurrence) }
                .onFailure { cause ->
                    logger.warn(
                        "Failed to capture directive snapshot for message {} index {} type {}",
                        message.id,
                        occurrence.directiveIndex,
                        occurrence.cardType,
                        cause,
                    )
                }
                .getOrNull()
                ?: return@mapNotNull null
            DirectiveSnapshotEntity.create(
                messageId = message.id,
                directiveIndex = occurrence.directiveIndex,
                cardType = occurrence.cardType,
                directiveHash = hash(occurrence.source),
                data = snapshot.payload,
                schemaVersion = snapshot.schemaVersion,
            )
        }
        repository.replaceForMessage(message.id, snapshots)
    }

    private fun assistantText(message: ChatMessage): String = message.content.blocks
        .filterIsInstance<TextContentBlock>()
        .joinToString("\n") { it.text }

    private fun hash(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }
}
