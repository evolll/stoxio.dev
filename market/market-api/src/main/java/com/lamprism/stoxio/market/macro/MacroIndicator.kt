package com.lamprism.stoxio.market.macro

import java.util.Locale

/**
 * Stable, region-independent identifier for one macroeconomic concept.
 *
 * The value is intentionally open-ended. Source collectors own the mapping from a concept to an
 * upstream series, while the frontend owns localized labels.
 *
 * @author RollW
 */
class MacroIndicator private constructor(
    val code: String,
) {

    override fun equals(other: Any?): Boolean {
        return other is MacroIndicator && other.code == code
    }

    override fun hashCode(): Int = code.hashCode()

    override fun toString(): String = code

    companion object {

        @JvmStatic
        fun of(raw: String): MacroIndicator {
            val normalized = raw.trim().uppercase(Locale.ROOT)
            require(normalized.isNotEmpty()) { "Macro indicator code must not be blank" }
            return MacroIndicator(normalized)
        }

        @JvmStatic
        fun parse(raw: String): MacroIndicator? {
            return runCatching { of(raw) }.getOrNull()
        }
    }
}
