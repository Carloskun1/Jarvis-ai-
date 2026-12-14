package com.dcm.jarvis.domain.assistant

/**
 * Foto del estado real de los subsistemas de voz, para el panel
 * «DCM JARVIS SYSTEM DIAGNOSTICS». Cada fila dice lo que el teléfono está
 * haciendo de verdad ahora mismo; nada se da por bueno sin comprobarlo.
 */
data class DiagnosticRow(
    val label: String,
    val value: String,
    val ok: Boolean
)

data class SystemDiagnostics(
    val phase: String = "En espera",
    val rows: List<DiagnosticRow> = emptyList(),
    val timings: List<DiagnosticRow> = emptyList(),
    val errors: List<String> = emptyList()
) {
    val allOk: Boolean get() = rows.all { it.ok }
}
