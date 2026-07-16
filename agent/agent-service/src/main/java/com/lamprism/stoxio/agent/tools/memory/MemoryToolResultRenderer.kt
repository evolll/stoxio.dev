package com.lamprism.stoxio.agent.tools.memory

import com.lamprism.stoxio.agent.tools.ToolResultText

/**
 * Renders durable-memory operations as model-readable text.
 *
 * Example:
 * ```
 * Memory index: 1 entry
 * 1. risk-tolerance | type: User preference [PREFERENCE] | summary: Balanced risk tolerance
 * ```
 *
 * Recalled content retains the same semantic type before the bounded body:
 * ```
 * Memory entry: risk-tolerance
 * Type: User preference [PREFERENCE]
 * <remembered_content>
 * Balanced risk tolerance
 * </remembered_content>
 * ```
 *
 * @author RollW
 */
object MemoryToolResultRenderer {

    fun renderIndex(value: MemoryIndexValue): String {
        if (value.entries.isEmpty()) {
            return "Memory index: empty."
        }
        return buildString {
            append("Memory index: ")
            append(value.entries.size)
            append(if (value.entries.size == 1) " entry" else " entries")
            for ((index, entry) in value.entries.withIndex()) {
                append("\n")
                append(index + 1)
                append(". ")
                append(entry.name)
                append(" | type: ")
                append(memoryTypeText(entry.type))
                append(" | summary: ")
                append(ToolResultText.inline(entry.description))
            }
        }
    }

    fun renderRecall(value: MemoryValue): String {
        val content = value.value
            ?: return "Memory entry '${ToolResultText.inline(value.key)}' was not found."
        return buildString {
            append("Memory entry: ")
            append(ToolResultText.inline(value.key))
            value.type?.takeIf { it.isNotBlank() }?.let { type ->
                append("\nType: ")
                append(memoryTypeText(type))
            }
            append("\n<remembered_content>\n")
            append(content)
            append("\n</remembered_content>")
        }
    }

    fun renderSave(value: MemoryAck): String = if (value.saved) {
        "Saved memory entry '${ToolResultText.inline(value.key)}'."
    } else {
        ToolResultText.failure("Memory entry '${value.key}' could not be saved.")
    }

    fun renderDelete(value: MemoryAck): String = if (value.saved) {
        "Deleted memory entry '${ToolResultText.inline(value.key)}'."
    } else {
        "Memory entry '${ToolResultText.inline(value.key)}' was not found or could not be deleted."
    }

    private fun memoryTypeText(code: String): String = when (code) {
        "PREFERENCE" -> ToolResultText.semanticCode("User preference", code)
        "FACT" -> ToolResultText.semanticCode("Durable fact", code)
        "WATCHLIST" -> ToolResultText.semanticCode("Watchlist", code)
        "TRADE_STYLE" -> ToolResultText.semanticCode("Trading style", code)
        else -> code
    }
}
