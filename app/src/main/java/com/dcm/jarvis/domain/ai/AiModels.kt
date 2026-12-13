package com.dcm.jarvis.domain.ai

enum class AiProviderId {
    OPENAI_COMPATIBLE,
    GEMINI
}

enum class ChatRole { USER, ASSISTANT }

data class ChatTurn(
    val role: ChatRole,
    val content: String,
    val imageBase64: String? = null,
    val imageMimeType: String? = null
)

data class AiConfig(
    val provider: AiProviderId,
    val baseUrl: String,
    val model: String,
    val apiKey: String,
    val temperature: Float,
    val maxTokens: Int = 1024
)

/** Error de IA con mensaje listo para mostrar y para leer en voz alta. */
class AiException(message: String, cause: Throwable? = null) : Exception(message, cause)
