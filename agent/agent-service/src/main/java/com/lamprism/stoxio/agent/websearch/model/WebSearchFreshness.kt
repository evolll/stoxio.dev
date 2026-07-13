package com.lamprism.stoxio.agent.websearch.model

enum class WebSearchFreshness {
    ANY,
    DAY,
    WEEK,
    MONTH,
    YEAR,
    ;

    companion object {
        fun parse(value: String): WebSearchFreshness? =
            entries.firstOrNull { freshness -> freshness.name.equals(value.trim(), ignoreCase = true) }
    }
}
