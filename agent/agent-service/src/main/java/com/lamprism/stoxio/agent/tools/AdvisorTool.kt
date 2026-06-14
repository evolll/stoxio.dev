package com.lamprism.stoxio.agent.tools

/**
 * Marker for a group of LLM-callable capabilities exposed to the investment advisor.
 *
 * Every tool bean implements this so the advisor factory can inject the full set as a list and
 * register them uniformly, instead of naming each one twice. Implementations carry methods annotated
 * with langchain4j's @Tool; this interface adds no members, it only makes the capability surface
 * discoverable and uniform.
 *
 * @author RollW
 */
interface AdvisorTool
