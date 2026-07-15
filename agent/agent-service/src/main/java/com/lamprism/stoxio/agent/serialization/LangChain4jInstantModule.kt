package com.lamprism.stoxio.agent.serialization

import com.fasterxml.jackson.core.JsonGenerator
import com.fasterxml.jackson.databind.SerializerProvider
import com.fasterxml.jackson.databind.module.SimpleModule
import com.fasterxml.jackson.databind.ser.std.StdSerializer
import java.time.Instant

class LangChain4jInstantModule : SimpleModule(NAME) {

    init {
        addSerializer(Instant::class.java, InstantSerializer)
    }

    private object InstantSerializer : StdSerializer<Instant>(Instant::class.java) {

        override fun serialize(value: Instant, generator: JsonGenerator, provider: SerializerProvider) {
            generator.writeString(value.toString())
        }
    }

    companion object {
        private const val NAME = "stoxio-langchain4j-instant"
    }
}
