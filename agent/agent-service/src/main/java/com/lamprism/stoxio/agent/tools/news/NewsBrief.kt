package com.lamprism.stoxio.agent.tools.news

/**
 * Slim news view returned to the LLM to keep token usage low. Carries the [id] so the model can
 * follow up with the news detail tool to read the full article body.
 *
 * @param id the stable identifier of the stored item, passed to the news detail tool
 * @param title the headline
 * @param source the upstream source name
 * @param publishedAt the publish time rendered as text
 *
 * @author RollW
 */
data class NewsBrief(
    val id: String,
    val title: String,
    val source: String,
    val publishedAt: String,
)
