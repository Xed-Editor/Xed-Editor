package com.rk.ai.chat

import ai.koog.http.client.KoogHttpClientException
import ai.koog.prompt.executor.clients.LLMClientException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AiErrorMessagesTest {
    @Test
    fun `authentication error extracts the provider message`() {
        val body =
            """
            {"error":{"message":"Authentication Fails, Your api key: ****428f is invalid","type":"authentication_error","param":null,"code":"authentication_error"}}
            """
                .trimIndent()
        val error = wrapped(KoogHttpClientException("OpenAILLMClient", statusCode = 401, errorBody = body))

        val info = error.toAiErrorInfo()

        assertEquals(AiErrorKind.AUTH, info.kind)
        assertEquals(401, info.statusCode)
        assertEquals("Authentication Fails, Your api key: ****428f is invalid", info.providerMessage)
    }

    @Test
    fun `rate limit and server errors map to distinct kinds`() {
        assertEquals(
            AiErrorKind.RATE_LIMIT,
            wrapped(KoogHttpClientException("OpenAILLMClient", statusCode = 429)).toAiErrorInfo().kind,
        )
        assertEquals(
            AiErrorKind.SERVER,
            wrapped(KoogHttpClientException("OpenAILLMClient", statusCode = 503)).toAiErrorInfo().kind,
        )
        assertEquals(
            AiErrorKind.BAD_REQUEST,
            wrapped(KoogHttpClientException("OpenAILLMClient", statusCode = 400)).toAiErrorInfo().kind,
        )
    }

    @Test
    fun `plain text and string errors are still readable`() {
        assertEquals(
            "Model not loaded",
            wrapped(KoogHttpClientException("OpenAILLMClient", statusCode = 404, errorBody = "Model not loaded"))
                .toAiErrorInfo()
                .providerMessage,
        )
        assertEquals(
            "quota exceeded",
            wrapped(
                    KoogHttpClientException(
                        "OpenAILLMClient",
                        statusCode = 400,
                        errorBody = """{"error":"quota exceeded"}""",
                    )
                )
                .toAiErrorInfo()
                .providerMessage,
        )
    }

    @Test
    fun `html and malformed json bodies are not dumped into the chat`() {
        assertNull(
            wrapped(
                    KoogHttpClientException("OpenAILLMClient", statusCode = 502, errorBody = "<html>Bad Gateway</html>")
                )
                .toAiErrorInfo()
                .providerMessage
        )
        assertNull(
            wrapped(KoogHttpClientException("OpenAILLMClient", statusCode = 500, errorBody = "{not json"))
                .toAiErrorInfo()
                .providerMessage
        )
    }

    @Test
    fun `transport failures are classified without a status code`() {
        val network = wrapped(KoogHttpClientException("OpenAILLMClient", cause = IOException("unreachable")))
        assertEquals(AiErrorKind.NETWORK, network.toAiErrorInfo().kind)

        val timeout = wrapped(KoogHttpClientException("OpenAILLMClient", cause = IOException("request timed out")))
        assertEquals(AiErrorKind.TIMEOUT, timeout.toAiErrorInfo().kind)
    }

    @Test
    fun `generic client errors keep only the useful line`() {
        val error = LLMClientException("OpenAILLMClient", "Unsupported attachment type")

        val info = error.toAiErrorInfo()

        assertEquals(AiErrorKind.UNKNOWN, info.kind)
        assertEquals("Unsupported attachment type", info.providerMessage)
    }

    private fun wrapped(http: KoogHttpClientException): Throwable =
        LLMClientException("OpenAILLMClient", http.message, http)
}
