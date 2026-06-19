package com.lamprism.stoxio.agent.service

/**
 * Thrown from a streaming callback to cooperatively abort an in-flight generation. The underlying
 * model library (langchain4j 1.16.2) exposes no hard cancellation handle, so the generation is
 * stopped by throwing at the next streaming checkpoint — token forwarding or, decisively, before a
 * tool executes — which both prevents the pending tool call and unwinds the tool-calling loop before
 * any further model round-trip. The library routes this to the stream's error handler, where the
 * turn is recognised as user-aborted (not a failure) and recorded as such for audit.
 *
 * @author RollW
 */
class GenerationCancelledException : RuntimeException("Generation cancelled by user")
