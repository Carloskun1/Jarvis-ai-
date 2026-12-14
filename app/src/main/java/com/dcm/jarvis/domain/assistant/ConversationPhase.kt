package com.dcm.jarvis.domain.assistant

/**
 * Máquina de estados real de una conversación por voz.
 *
 * `IDLE → WAKE_WORD → GREETING → LISTENING → PROCESSING → EXECUTING → SPEAKING → LISTENING`
 *
 * GREETING y LISTENING ocurren a la vez: el saludo se reproduce mientras el
 * micrófono ya está preparado, que es lo que elimina la espera entre «Jarvis»
 * y la orden. La interfaz sigue usando [AssistantPhase]; este estado añade el
 * detalle fino que se muestra en el diagnóstico.
 */
enum class ConversationPhase(val label: String) {
    IDLE("En espera"),
    WAKE_WORD("Esperando «Jarvis»"),
    GREETING("Saludo inmediato"),
    LISTENING("Escuchando tu orden"),
    PROCESSING("Procesando la orden"),
    EXECUTING("Ejecutando en el teléfono"),
    SPEAKING("Respondiendo");

    val uiPhase: AssistantPhase
        get() = when (this) {
            IDLE, WAKE_WORD -> AssistantPhase.IDLE
            GREETING, SPEAKING -> AssistantPhase.SPEAKING
            LISTENING -> AssistantPhase.LISTENING
            PROCESSING, EXECUTING -> AssistantPhase.THINKING
        }
}
