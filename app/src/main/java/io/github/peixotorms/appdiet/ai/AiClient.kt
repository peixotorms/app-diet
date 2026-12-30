package io.github.peixotorms.appdiet.ai

import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

enum class ApiFormat(val label: String, val path: String) {
    CHAT("Chat completions", "/chat/completions"),
    RESPONSES("Responses", "/responses"),
}

/** An empty [effort] leaves the reasoning setting out of the request. */
data class AiSettings(
    val endpoint: String = "https://api.openai.com/v1",
    val format: ApiFormat = ApiFormat.CHAT,
    val apiKey: String = "",
    val model: String = "",
    val effort: String = "",
) {
    val isReady get() = endpoint.isNotBlank() && model.isNotBlank()

    /** Where requests go. Accepts a base address, or the full address of either format. */
    val url: String
        get() {
            var base = endpoint.trim().trimEnd('/')
            ApiFormat.entries.forEach { base = base.removeSuffix(it.path) }
            if (!base.contains("://")) base = "https://$base"
            return base + format.path
        }

    companion object {
        val EFFORTS = listOf("", "none", "minimal", "low", "medium", "high", "xhigh")
    }
}

class AiException(message: String) : Exception(message)

/** The request body. [images] are data URLs. No token limit is ever sent. */
fun requestBody(settings: AiSettings, instructions: String, text: String, images: List<String>): JSONObject {
    val content = JSONArray()
    return when (settings.format) {
        ApiFormat.CHAT -> {
            content.put(JSONObject().put("type", "text").put("text", text))
            images.forEach {
                content.put(
                    JSONObject().put("type", "image_url")
                        .put("image_url", JSONObject().put("url", it).put("detail", "high")),
                )
            }
            JSONObject()
                .put("model", settings.model.trim())
                .put(
                    "messages",
                    JSONArray()
                        .put(JSONObject().put("role", "system").put("content", instructions))
                        .put(JSONObject().put("role", "user").put("content", content)),
                )
                .apply { if (settings.effort.isNotEmpty()) put("reasoning_effort", settings.effort) }
        }

        ApiFormat.RESPONSES -> {
            content.put(JSONObject().put("type", "input_text").put("text", text))
            images.forEach {
                content.put(JSONObject().put("type", "input_image").put("image_url", it).put("detail", "high"))
            }
            JSONObject()
                .put("model", settings.model.trim())
                .put("instructions", instructions)
                .put("input", JSONArray().put(JSONObject().put("role", "user").put("content", content)))
                .put("store", false) // otherwise the server keeps the photos for a while
                .apply { if (settings.effort.isNotEmpty()) put("reasoning", JSONObject().put("effort", settings.effort)) }
        }
    }
}

/** The text the model wrote, from a response body of either format. */
fun replyText(format: ApiFormat, body: String): String {
    val json = try {
        JSONObject(body)
    } catch (_: JSONException) {
        throw AiException("The server did not answer with JSON. Check the endpoint in AI Settings.")
    }
    errorMessage(json)?.let { throw AiException(it) }
    val text = when (format) {
        ApiFormat.CHAT -> {
            val message = json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
            when (val content = message?.opt("content")) {
                is String -> content
                is JSONArray -> content.objects().joinToString("") { it.optString("text") }
                else -> message?.optString("refusal").orEmpty().let { if (it == "null") "" else it }
            }
        }

        ApiFormat.RESPONSES -> json.optJSONArray("output")?.objects().orEmpty()
            .filter { it.optString("type") == "message" }
            .flatMap { it.optJSONArray("content")?.objects().orEmpty() }
            .joinToString("") { it.optString("text").ifEmpty { it.optString("refusal") } }
    }
    if (text.isBlank()) throw AiException("The model sent an empty answer. Try again, or pick another model in AI Settings.")
    return text
}

private fun errorMessage(json: JSONObject): String? = when (val error = json.opt("error")) {
    is JSONObject -> error.optString("message").ifBlank { error.toString() }
    is String -> error.ifBlank { null }
    else -> null
}

fun httpError(status: Int, body: String): AiException {
    val detail = try {
        errorMessage(JSONObject(body))
    } catch (_: JSONException) {
        null
    }
    val hint = when (status) {
        401, 403 -> "The server refused the API key."
        404 -> "The server does not know this address or model."
        413 -> "The photos are too large for this server. Send fewer at a time."
        429 -> "The server says there were too many requests, or the account has no credit left."
        in 500..599 -> "The AI server has a problem. Try again in a moment."
        else -> "The server refused the request."
    }
    return AiException("$hint (${detail?.take(300) ?: "HTTP $status"})")
}

/** Sends one question and waits for the whole answer. Cancelling the coroutine closes the connection. */
suspend fun askAi(settings: AiSettings, instructions: String, text: String, images: List<String> = emptyList()): String {
    if (!settings.isReady) throw AiException("Add your AI endpoint and model in AI Settings first.")
    val url = try {
        URL(settings.url)
    } catch (_: MalformedURLException) {
        throw AiException("The endpoint in AI Settings is not a valid address.")
    }
    return suspendCancellableCoroutine { continuation ->
        val connection = url.openConnection() as HttpURLConnection
        continuation.invokeOnCancellation {
            // Closing touches the network, which Android forbids on the main thread.
            CoroutineScope(Dispatchers.IO).launch { connection.disconnect() }
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val reply = connection.exchange(settings, requestBody(settings, instructions, text, images))
                continuation.resume(reply)
            } catch (e: Exception) {
                continuation.resumeWithException(readable(e, url))
            } finally {
                connection.disconnect()
            }
        }
    }
}

private fun HttpURLConnection.exchange(settings: AiSettings, body: JSONObject): String {
    val bytes = body.toString().toByteArray()
    requestMethod = "POST"
    connectTimeout = 20_000
    readTimeout = 300_000 // reasoning models can think for minutes before the first byte
    doOutput = true
    setFixedLengthStreamingMode(bytes.size)
    setRequestProperty("Content-Type", "application/json")
    setRequestProperty("Accept", "application/json")
    if (settings.apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer ${settings.apiKey.trim()}")
    outputStream.use { it.write(bytes) }
    val status = responseCode
    if (status !in 200..299) {
        throw httpError(status, errorStream?.use { it.readBytes().decodeToString() }.orEmpty())
    }
    return replyText(settings.format, inputStream.use { it.readBytes().decodeToString() })
}

private fun readable(e: Exception, url: URL): Exception = when (e) {
    is AiException -> e
    is UnknownHostException -> AiException("Cannot reach ${url.host}. Check the internet connection and the endpoint.")
    is ConnectException -> AiException("Nothing answers at ${url.host}. Check the endpoint in AI Settings.")
    is SocketTimeoutException -> AiException("The server took too long to answer. Try again, or lower the reasoning effort.")
    is IOException -> AiException("The connection was lost before the answer arrived. Try again.")
    else -> AiException("Could not send the request: ${e.message}")
}

fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
