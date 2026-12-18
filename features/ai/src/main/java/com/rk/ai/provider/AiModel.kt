package com.rk.ai.provider

import ai.koog.prompt.llm.LLMCapability
import ai.koog.prompt.llm.LLMProvider
import ai.koog.prompt.llm.LLModel

data class AiModel(
    val id: String,
    val providerId: String,
    val displayName: String = id,
    val capabilities: List<LLMCapability> = DEFAULT_CAPABILITIES,
    val contextWindowTokens: Int? = null,
    /** The exact koog definition to send, for providers that resolve models by [LLModel]. */
    val llmModel: LLModel? = null,
) {
    fun toLLModel(provider: LLMProvider): LLModel =
        llmModel ?: LLModel(provider = provider, id = id, capabilities = capabilities)

    /** True when the model can accept a reasoning-effort hint. */
    val supportsReasoningEffort: Boolean
        get() = capabilities.contains(LLMCapability.Thinking)

    companion object {
        /** The capabilities a tool-calling chat model needs. */
        val DEFAULT_CAPABILITIES: List<LLMCapability> =
            listOf(
                LLMCapability.Temperature,
                LLMCapability.Tools,
                LLMCapability.ToolChoice,
                LLMCapability.Completion,
                LLMCapability.OpenAIEndpoint.Completions,
            )

        /** Default capabilities plus reasoning-effort support. */
        val REASONING_CAPABILITIES: List<LLMCapability> = DEFAULT_CAPABILITIES + LLMCapability.Thinking
    }
}
