package com.dcm.jarvis.system.wake

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

/**
 * Descarga y prepara el modelo de voz pequeño en español de Vosk. Se baja una
 * única vez (~40 MB) y queda en el almacenamiento privado; después funciona
 * siempre sin conexión y sin ninguna clave ni cuenta.
 */
class WakeModelManager(private val context: Context) {

    data class Progress(val phase: String, val percent: Int? = null)

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val modelsRoot: File get() = File(context.filesDir, "vosk")

    /** Primer directorio de modelo válido ya instalado, si existe. */
    fun installedModel(): File? = modelsRoot
        .listFiles()
        ?.filter { it.isDirectory }
        ?.firstOrNull { File(it, "am").isFile && File(it, "conf").isDirectory }

    /**
     * Garantiza el modelo instalado: lo descarga si falta y devuelve su ruta.
     * Devuelve null si no se pudo preparar (sin red, disco lleno…).
     */
    suspend fun ensureModel(onProgress: (Progress) -> Unit): File? = withContext(Dispatchers.IO) {
        installedModel()?.let { return@withContext it }
        try {
            modelsRoot.mkdirs()
            val zip = File(context.cacheDir, "vosk-model.zip")
            download(zip, onProgress)
            val installed = unzip(zip, modelsRoot)
            zip.delete()
            installed
        } catch (t: Throwable) {
            null
        }
    }

    private fun download(target: File, onProgress: (Progress) -> Unit) {
        val request = Request.Builder().url(MODEL_URL).build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            val body = response.body ?: error("Respuesta vacía del servidor de modelos")
            val total = body.contentLength()
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    var lastReported = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        done += read
                        if (total > 0) {
                            val percent = ((done * 100) / total).toInt()
                            if (percent != lastReported) {
                                lastReported = percent
                                onProgress(Progress("Descargando modelo de voz", percent))
                            }
                        }
                    }
                }
            }
        }
    }

    private fun unzip(zip: File, into: File): File? {
        ZipFile(zip).use { archive ->
            val entries = archive.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.name.contains("..")) continue
                val out = File(into, entry.name)
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    archive.getInputStream(entry).use { input ->
                        out.outputStream().use { output -> input.copyTo(output) }
                    }
                }
            }
            return into.listFiles()
                ?.filter { it.isDirectory }
                ?.firstOrNull { File(it, "am").isFile && File(it, "conf").isDirectory }
        }
    }

    companion object {
        /** Modelo pequeño en español, ideal para móviles y con licencia Apache 2.0. */
        const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip"
        const val MODEL_LABEL = "Vosk · español pequeño (~40 MB)"
    }
}
