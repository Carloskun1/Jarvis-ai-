package com.dcm.jarvis.domain.ai

import com.dcm.jarvis.data.prefs.SettingsRepository
import com.dcm.jarvis.data.security.SecureKeyStore
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

object NetworkUtils {
    fun isOnline(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

/** Cliente HTTP compartido con tiempos de espera conservadores para móvil. */
internal object Http {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    val json = "application/json; charset=utf-8".toMediaType()

    /** Convierte el cuerpo de la respuesta en JSON; si no lo es, lanza un error legible. */
    fun parse(raw: String): JSONObject = try {
        JSONObject(raw)
    } catch (e: JSONException) {
        throw AiException("El proveedor devolvió una respuesta que no es JSON. Revisa la dirección base y el modelo en Ajustes.")
    }

    fun postJson(url: String, body: String, headers: Map<String, String> = emptyMap()): String {
        val builder = Request.Builder().url(url).post(body.toRequestBody(json))
        headers.forEach { (k, v) -> builder.addHeader(k, v) }
        Http.client.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw AiException(mapHttpError(response.code, text))
            }
            return text
        }
    }

    fun mapHttpError(code: Int, raw: String): String {
        val detail = runCatching {
            val obj = JSONObject(raw)
            obj.optJSONObject("error")?.optString("message")
                ?: obj.optString("message")
        }.getOrNull()?.takeIf { it.isNotBlank() }
        return when (code) {
            400 -> "La solicitud fue rechazada por el proveedor${detail?.let { ": $it" } ?: "."}"
            401, 403 -> "La clave API no es válida o no tiene permiso para este modelo."
            404 -> "El modelo o la dirección del proveedor no existe. Revisa Ajustes."
            413 -> "La imagen es demasiado grande para el proveedor."
            429 -> "Has alcanzado el límite de peticiones del proveedor. Inténtalo en unos segundos."
            in 500..599 -> "El proveedor de IA está caído o sobrecargado. Inténtalo más tarde."
            else -> "Error del proveedor ($code)${detail?.let { ": $it" } ?: "."}"
        }
    }
}

class AiRepository(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val keyStore: SecureKeyStore
) {

    private val settings = settingsRepository.settings

    /** Ejecuta una conversación completa y devuelve el texto del modelo. */
    suspend fun complete(
        history: List<ChatTurn>,
        systemPrompt: String,
        useVisionModel: Boolean = false,
        imageTurn: ChatTurn? = null
    ): String = withContext(Dispatchers.IO) {
        val current = settings.first()
        if (!NetworkUtils.isOnline(context)) {
            throw AiException("No hay conexión a Internet. Revisa tu red o usa los comandos locales del teléfono.")
        }
        val apiKey = keyStore.read(keyName(current.provider))
            ?: throw AiException("Falta la clave API. Ábrela en Ajustes › Inteligencia artificial.")
        val config = AiConfig(
            provider = current.provider,
            baseUrl = current.baseUrl,
            model = if (useVisionModel) current.activeVisionModel else current.activeModel,
            apiKey = apiKey,
            temperature = current.temperature
        )
        val turns = if (imageTurn != null) history + imageTurn else history

        var lastError: AiException? = null
        repeat(2) { attempt ->
            try {
                return@withContext when (config.provider) {
                    AiProviderId.OPENAI_COMPATIBLE -> OpenAiCompatibleProvider.complete(config, systemPrompt, turns)
                    AiProviderId.GEMINI -> GeminiProvider.complete(config, systemPrompt, turns)
                }
            } catch (e: AiException) {
                lastError = e
                // Solo se reintenta ante fallos de red; un 401 no mejora reintentando.
                if (!e.message.orEmpty().contains("conexión", ignoreCase = true)) throw e
            } catch (e: IOException) {
                lastError = AiException("No se pudo conectar con el proveedor de IA. Revisa tu conexión.", e)
            }
            kotlinx.coroutines.delay(700)
        }
        throw lastError ?: AiException("No se pudo completar la solicitud.")
    }

    fun keyName(provider: AiProviderId): String = when (provider) {
        AiProviderId.GEMINI -> "gemini_api_key"
        AiProviderId.OPENAI_COMPATIBLE -> "openai_api_key"
    }

    suspend fun currentProvider(): AiProviderId = settings.first().provider
}

private object OpenAiCompatibleProvider {
    fun complete(config: AiConfig, systemPrompt: String, turns: List<ChatTurn>): String {
        val base = config.baseUrl.trimEnd('/')
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        turns.forEach { turn ->
            val obj = JSONObject()
                .put("role", if (turn.role == ChatRole.USER) "user" else "assistant")
            if (turn.imageBase64 != null) {
                val parts = JSONArray()
                parts.put(JSONObject().put("type", "text").put("text", turn.content.ifBlank { "Describe esta imagen." }))
                parts.put(
                    JSONObject().put("type", "image_url").put(
                        "image_url",
                        JSONObject().put(
                            "url",
                            "data:${turn.imageMimeType ?: "image/jpeg"};base64,${turn.imageBase64}"
                        )
                    )
                )
                obj.put("content", parts)
            } else {
                obj.put("content", turn.content)
            }
            messages.put(obj)
        }
        val body = JSONObject()
            .put("model", config.model)
            .put("temperature", config.temperature.toDouble())
            .put("max_tokens", config.maxTokens)
            .put("messages", messages)
        val raw = Http.postJson(
            url = url,
            body = body.toString(),
            headers = mapOf("Authorization" to "Bearer ${config.apiKey}")
        )
        val root = Http.parse(raw)
        val content = root.optJSONArray("choices")?.optJSONObject(0)
            ?.optJSONObject("message")?.opt("content")
        val text = when (content) {
            is String -> content
            is JSONArray -> buildString {
                for (i in 0 until content.length()) {
                    val part = content.optJSONObject(i)
                    if (part?.optString("type") == "text") append(part.optString("text"))
                }
            }
            else -> ""
        }
        if (text.isBlank()) throw AiException("El proveedor devolvió una respuesta vacía.")
        return text.trim()
    }
}

private object GeminiProvider {
    fun complete(config: AiConfig, systemPrompt: String, turns: List<ChatTurn>): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/${config.model}:generateContent"
        val contents = JSONArray()
        turns.forEach { turn ->
            val parts = JSONArray()
            if (turn.imageBase64 != null) {
                parts.put(
                    JSONObject().put("inline_data", JSONObject()
                        .put("mime_type", turn.imageMimeType ?: "image/jpeg")
                        .put("data", turn.imageBase64))
                )
            }
            parts.put(JSONObject().put("text", turn.content.ifBlank { "Describe esta imagen." }))
            contents.put(
                JSONObject()
                    .put("role", if (turn.role == ChatRole.USER) "user" else "model")
                    .put("parts", parts)
            )
        }
        val body = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            .put("contents", contents)
            .put(
                "generationConfig",
                JSONObject().put("temperature", config.temperature.toDouble()).put("maxOutputTokens", config.maxTokens)
            )
        val raw = Http.postJson(
            url = url,
            body = body.toString(),
            headers = mapOf("x-goog-api-key" to config.apiKey)
        )
        val root = Http.parse(raw)
        val parts = root.optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
        val text = buildString {
            for (i in 0 until parts.length()) {
                append(parts.optJSONObject(i)?.optString("text").orEmpty())
            }
        }
        if (text.isBlank()) {
            val blocked = root.optJSONObject("promptFeedback")?.optString("blockReason")
            throw AiException(
                if (!blocked.isNullOrBlank()) "La solicitud fue bloqueada por las políticas del modelo ($blocked)."
                else "El proveedor devolvió una respuesta vacía."
            )
        }
        return text.trim()
    }
}
