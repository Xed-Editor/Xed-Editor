package com.rk.ai.provider

import ai.koog.prompt.executor.clients.openai.OpenAIChatParams
import ai.koog.prompt.executor.clients.openai.base.models.ReasoningEffort
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AiEffortTest {
    @Test
    fun `auto leaves the provider default untouched`() {
        assertNull(AiEffort.AUTO.openAiParams(BuiltinProviders.DEEPSEEK_ID))
    }

    @Test
    fun `standard levels map to OpenAI reasoning effort`() {
        assertEquals(
            ReasoningEffort.LOW,
            (AiEffort.LOW.openAiParams(BuiltinProviders.OPENAI_ID) as OpenAIChatParams).reasoningEffort,
        )
        assertEquals(
            ReasoningEffort.MEDIUM,
            (AiEffort.MEDIUM.openAiParams(BuiltinProviders.OPENAI_ID) as OpenAIChatParams).reasoningEffort,
        )
        assertEquals(
            ReasoningEffort.HIGH,
            (AiEffort.HIGH.openAiParams(BuiltinProviders.OPENAI_ID) as OpenAIChatParams).reasoningEffort,
        )
    }

    @Test
    fun `max is only sent to providers that accept it`() {
        val deepSeek = AiEffort.MAX.openAiParams(BuiltinProviders.DEEPSEEK_ID) as OpenAIChatParams
        assertEquals(JsonPrimitive("max"), deepSeek.additionalProperties?.get("reasoning_effort"))

        val custom = AiEffort.MAX.openAiParams("custom-12345678") as OpenAIChatParams
        assertEquals(JsonPrimitive("max"), custom.additionalProperties?.get("reasoning_effort"))

        val openAi = AiEffort.MAX.openAiParams(BuiltinProviders.OPENAI_ID) as OpenAIChatParams
        assertEquals(JsonPrimitive("high"), openAi.additionalProperties?.get("reasoning_effort"))
    }
}
