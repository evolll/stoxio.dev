package com.lamprism.stoxio.agent.snapshot

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Parses complete directive fenced blocks from assistant text.
 *
 * @author RollW
 */
@Component
class DirectiveBlockParser(
    private val objectMapper: ObjectMapper,
) {

    fun parse(text: String): List<DirectiveOccurrence> {
        if (text.isBlank()) {
            return emptyList()
        }
        val occurrences = mutableListOf<DirectiveOccurrence>()
        val body = StringBuilder()
        var insideDirective = false
        var sourceStart = ""
        for (line in text.lineSequence()) {
            val trimmed = line.trimStart()
            if (!insideDirective) {
                if (trimmed.startsWith(DIRECTIVE_OPENING)) {
                    insideDirective = true
                    sourceStart = line
                    body.clear()
                }
                continue
            }
            if (line.trim() == FENCE_CLOSING) {
                readOccurrence(body.toString(), sourceStart, occurrences.size)?.let { occurrences.add(it) }
                insideDirective = false
                sourceStart = ""
                body.clear()
            } else {
                if (body.isNotEmpty()) {
                    body.append('\n')
                }
                body.append(line)
            }
        }
        return occurrences
    }

    private fun readOccurrence(body: String, sourceStart: String, index: Int): DirectiveOccurrence? {
        val trimmed = body.trim()
        if (!trimmed.startsWith("{")) {
            return null
        }
        val header = runCatching { objectMapper.readValue(trimmed, DirectiveHeader::class.java) }.getOrNull()
            ?: return null
        val type = cardType(header) ?: return null
        return DirectiveOccurrence(
            directiveIndex = index,
            cardType = type,
            source = sourceStart + "\n" + body + "\n" + FENCE_CLOSING,
        )
    }

    private fun cardType(header: DirectiveHeader): String? {
        val value = header.type.trim()
        return value.ifEmpty { null }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private data class DirectiveHeader(
        val type: String = "",
    )

    companion object {
        private const val DIRECTIVE_OPENING = "```directive"
        private const val FENCE_CLOSING = "```"
    }
}
