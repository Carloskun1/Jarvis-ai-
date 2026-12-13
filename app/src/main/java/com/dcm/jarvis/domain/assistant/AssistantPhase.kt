package com.dcm.jarvis.domain.assistant

/** Fases reales del asistente; alimentan el núcleo holográfico y la etiqueta de estado. */
enum class AssistantPhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR,
    OFFLINE
}
