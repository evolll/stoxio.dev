package com.lamprism.stoxio.market.board

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.MarketErrorCode
import java.security.MessageDigest

/**
 * The self-owned, deterministic identifier for a board, rendered as "BOARDTYPE.slug" (for example
 * "BOARD_INDUSTRY.b3a1c9d2"). The slug is a stable short hash of the board's display name, so the
 * id is ours and never exposes or depends on an upstream platform's board code. Upstream codes live
 * only in the board row's per-source mapping.
 *
 * @param type the board kind, which prefixes the canonical id
 * @param slug the stable name-derived slug
 *
 * @author RollW
 */
data class BoardId(
    val type: BoardType,
    val slug: String,
) {

    /**
     * The single external id, "BOARD_TYPE.slug" (for example "BOARD_INDUSTRY.b3a1c9d2").
     */
    val canonical: String
        get() = "BOARD_${type.name}$SEPARATOR$slug"

    override fun toString(): String {
        return canonical
    }

    companion object {

        private const val SEPARATOR = "."
        private const val SLUG_LENGTH = 12

        /**
         * Builds a board id for [type] from its display [name], deriving a stable slug as a short hex
         * hash of the name. The same name always yields the same id, so re-collecting a board updates
         * its row rather than creating a duplicate, without needing a pinyin transliteration.
         */
        @JvmStatic
        fun of(type: BoardType, name: String): BoardId {
            val normalized = name.trim()
            if (normalized.isEmpty()) {
                throw StoxioException(MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID)
            }
            return BoardId(type, slugOf(normalized))
        }

        /**
         * Parses a canonical board id such as "BOARD_INDUSTRY.b3a1c9d2" back into a [BoardId].
         */
        @JvmStatic
        fun parse(value: String): BoardId {
            val trimmed = value.trim()
            val separatorIndex = trimmed.indexOf(SEPARATOR)
            if (separatorIndex <= 0 || separatorIndex == trimmed.length - 1) {
                throw StoxioException(MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID)
            }
            val typeSegment = trimmed.substring(0, separatorIndex).removePrefix("BOARD_")
            val slug = trimmed.substring(separatorIndex + 1)
            val type = runCatching {
                BoardType.valueOf(typeSegment.uppercase())
            }.getOrElse {
                throw StoxioException(MarketErrorCode.ERROR_INVALID_INSTRUMENT_ID)
            }
            return BoardId(type, slug)
        }

        private fun slugOf(name: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(name.toByteArray(Charsets.UTF_8))
            return buildString {
                for (b in digest) {
                    append(((b.toInt() and 0xFF) + 0x100).toString(16).substring(1))
                    if (length >= SLUG_LENGTH) {
                        break
                    }
                }
            }.substring(0, SLUG_LENGTH)
        }
    }
}
