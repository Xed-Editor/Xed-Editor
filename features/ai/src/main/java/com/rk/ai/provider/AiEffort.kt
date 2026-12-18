package com.rk.ai.provider

import ai.koog.prompt.executor.clients.openai.OpenAIChatParams
import ai.koog.prompt.executor.clients.openai.base.models.ReasoningEffort
import ai.koog.prompt.params.LLMParams
import kotlinx.serialization.json.JsonPrimitive

/** How much effort a reasoning-capable model should spend before answering. */
enum class AiEffort {
    AUTO,
    LOW,
    MEDIUM,
    HIGH,
    MAX,
}

/**
 * Maps the app-wide effort setting to OpenAI chat-completions parameters.
 *
 * Returns null for [AiEffort.AUTO], leaving the provider's own default in place. Models that do not advertise
 * [ai.koog.prompt.llm.LLMCapability.Thinking] are filtered out before this is called, so the parameter is never sent to
 * models that cannot use it.
 */
internal fun AiEffort.openAiParams(providerId: String): LLMParams? =
    when (this) {
        AiEffort.AUTO -> null
        AiEffort.LOW -> OpenAIChatParams(reasoningEffort = ReasoningEffort.LOW)
        AiEffort.MEDIUM -> OpenAIChatParams(reasoningEffort = ReasoningEffort.MEDIUM)
        AiEffort.HIGH -> OpenAIChatParams(reasoningEffort = ReasoningEffort.HIGH)
        // Koog's ReasoningEffort enum stops at high, but DeepSeek and custom endpoints also accept max.
        // OpenAI's own chat-completions endpoint would reject it, so fall back to its highest standard level.
        AiEffort.MAX ->
            OpenAIChatParams(
                additionalProperties =
                    mapOf(
                        "reasoning_effort" to
                            JsonPrimitive(
                                if (
                                    providerId == BuiltinProviders.DEEPSEEK_ID || CustomProviders.isCustom(providerId)
                                ) {
                                    "max"
                                } else {
                                    "high"
                                }
                            )
                    )
            )
    }
