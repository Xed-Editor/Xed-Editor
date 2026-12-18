package com.rk.ai.chat

import ai.koog.http.client.KoogHttpClientException
import com.rk.resources.getFilledString
import com.rk.resources.getString
import com.rk.resources.strings
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Broad failure classes we can explain without showing the provider's raw JSON. */
internal enum class AiErrorKind {
    AUTH,
    NOT_FOUND,
    RATE_LIMIT,
    BAD_REQUEST,
    SERVER,
    TIMEOUT,
    NETWORK,
    UNKNOWN,
}

/** The friendly parts extracted from a failed request. */
internal data class AiErrorInfo(
    val kind: AiErrorKind,
    val statusCode: Int? = null,
    val providerMessage: String? = null,
)

/** Turns a provider or transport exception into a short, human-readable chat error. */
internal fun Throwable.aiDisplayMessage(): String {
    val info = toAiErrorInfo()
    val headline =
        when (info.kind) {
            AiErrorKind.AUTH -> strings.ai_error_auth.getFilledString(info.statusCode ?: 401)
            AiErrorKind.NOT_FOUND -> strings.ai_error_not_found.getFilledString(info.statusCode ?: 404)
            AiErrorKind.RATE_LIMIT -> strings.ai_error_rate_limit.getFilledString(info.statusCode ?: 429)
            AiErrorKind.BAD_REQUEST -> strings.ai_error_bad_request.getFilledString(info.statusCode ?: 400)
            AiErrorKind.SERVER -> strings.ai_error_server.getFilledString(info.statusCode ?: 500)
            AiErrorKind.TIMEOUT -> strings.ai_error_timeout.getString()
            AiErrorKind.NETWORK -> strings.ai_error_network.getString()
            AiErrorKind.UNKNOWN ->
                if (info.statusCode != null) {
                    strings.ai_error_http.getFilledString(info.statusCode)
                } else {
                    strings.ai_request_failed.getString()
                }
        }
    val detail = info.providerMessage?.takeIf { it.isNotBlank() }
    return if (detail == null) headline else "$headline\n$detail"
}

internal fun Throwable.toAiErrorInfo(): AiErrorInfo {
    val http = findCause<KoogHttpClientException>()
    val status = http?.statusCode
    val detail = extractProviderMessage(http?.errorBody)
    if (status != null) {
        val kind =
            when (status) {
                401,
                403 -> AiErrorKind.AUTH
                404 -> AiErrorKind.NOT_FOUND
                429 -> AiErrorKind.RATE_LIMIT
                400,
                422 -> AiErrorKind.BAD_REQUEST
                408 -> AiErrorKind.TIMEOUT
                in 500..599 -> AiErrorKind.SERVER
                else -> AiErrorKind.UNKNOWN
            }
        return AiErrorInfo(kind = kind, statusCode = status, providerMessage = detail)
    }
    if (isTimeout()) return AiErrorInfo(AiErrorKind.TIMEOUT, providerMessage = detail)
    if (isNetworkFailure()) return AiErrorInfo(AiErrorKind.NETWORK, providerMessage = detail)
    return AiErrorInfo(AiErrorKind.UNKNOWN, providerMessage = detail ?: genericDetail())
}

private inline fun <reified T : Throwable> Throwable.findCause(): T? {
    var current: Throwable? = this
    repeat(MAX_CAUSE_DEPTH) {
        if (current == null) return null
        if (current is T) return current
        current = current.cause
    }
    return null
}

private fun Throwable.isTimeout(): Boolean {
    var current: Throwable? = this
    repeat(MAX_CAUSE_DEPTH) {
        if (current == null) return false
        if (
            current is SocketTimeoutException ||
                current::class.simpleName.orEmpty().contains("Timeout", ignoreCase = true) ||
                current.message.orEmpty().contains("timed out", ignoreCase = true)
        ) {
            return true
        }
        current = current.cause
    }
    return false
}

private fun Throwable.isNetworkFailure(): Boolean {
    var current: Throwable? = this
    repeat(MAX_CAUSE_DEPTH) {
        if (current == null) return false
        val name = current::class.simpleName.orEmpty()
        if (
            current is IOException ||
                name.contains("UnresolvedAddress") ||
                name.contains("UnknownHost") ||
                name.contains("ConnectException")
        ) {
            return true
        }
        current = current.cause
    }
    return false
}

/** Pulls the human-readable message out of common OpenAI-compatible error bodies. */
private fun extractProviderMessage(body: String?): String? {
    val trimmed = body?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val parsed = runCatching {
        val root = Json.parseToJsonElement(trimmed)
        if (root is JsonObject) {
            when (val error = root["error"]) {
                is JsonObject ->
                    error.stringValue("message") ?: error.stringValue("detail") ?: error.stringValue("code")
                is JsonPrimitive -> error.content.takeIf { error.isString }
                else -> root.stringValue("message") ?: root.stringValue("detail") ?: root.stringValue("msg")
            }
        } else {
            null
        }
    }
        .getOrNull()
    val message = parsed?.cleanDetail()?.takeIf { it.isNotEmpty() }
    if (message != null) return message
    // Plain-text bodies can explain a failure; JSON that failed to parse and HTML pages cannot.
    if (trimmed.startsWith("<") || trimmed.startsWith("{") || trimmed.startsWith("[")) return null
    return trimmed.cleanDetail().takeIf { it.isNotEmpty() }
}

private fun JsonObject.stringValue(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

/** Uses the last interesting line of an arbitrary exception instead of Koog's client preamble. */
private fun Throwable.genericDetail(): String? {
    val lines =
        message.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("Error from client:") }
    val useful = lines.lastOrNull { it.startsWith("Message:") }?.removePrefix("Message:")?.trim()
    return (useful ?: lines.lastOrNull())?.cleanDetail()?.takeIf { it.isNotEmpty() }
}

private fun String.cleanDetail(): String {
    val collapsed = trim().replace(WHITESPACE, " ")
    return if (collapsed.length <= MAX_ERROR_DETAIL_CHARS) {
        collapsed
    } else {
        collapsed.take(MAX_ERROR_DETAIL_CHARS - 1).trimEnd() + "…"
    }
}

private const val MAX_CAUSE_DEPTH = 8
private const val MAX_ERROR_DETAIL_CHARS = 240
private val WHITESPACE = Regex("\\s+")
