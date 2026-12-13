package com.dcm.jarvis.system.wake

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

/**
 * Descarga y prepara el modelo de voz pequeño en español de Vosk. Se baja una
 * única vez (~40 MB) y queda en el almacenamiento privado; después funciona
 * siempre sin conexión y sin ninguna clave ni cuenta.
 */
class WakeModelManager(private val context: Context) {

    data class Progress(val phase: String, val percent: Int? = null)

    data class Source(val label: String, val url: String)

    private class Failure(val reason: String) : Exception(reason)

    /** Motivo legible del último intento fallido, para mostrarlo en la app. */
    @Volatile
    var lastFailure: String? = null
        private set

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val modelsRoot: File get() = File(context.filesDir, "vosk")

    /** Primer directorio de modelo válido ya instalado, si existe. */
    fun installedModel(): File? = modelsRoot
        .listFiles()
        ?.firstOrNull { isModelDir(it) }

    /**
     * Garantiza el modelo instalado: lo descarga si falta y devuelve su ruta.
     * Devuelve null si no se pudo preparar; [lastFailure] explica por qué.
     */
    suspend fun ensureModel(onProgress: (Progress) -> Unit): File? = withContext(Dispatchers.IO) {
        installedModel()?.let { return@withContext it }
        lastFailure = null
        if (!hasFreeSpace()) {
            lastFailure = "no hay espacio libre suficiente en el teléfono"
            return@withContext null
        }
        modelsRoot.mkdirs()
        val zip = File(context.cacheDir, "vosk-model.zip")
        for (source in SOURCES) {
            repeat(ATTEMPTS_PER_SOURCE) { attempt ->
                try {
                    fetch(source, zip, onProgress)
                    onProgress(Progress("Instalando modelo de voz"))
                    val installed = unzip(zip, modelsRoot)
                    if (installed != null) {
                        zip.delete()
                        lastFailure = null
                        return@withContext installed
                    }
                    zip.delete()
                    lastFailure = "el archivo descargado no contiene el modelo de voz"
                } catch (f: Failure) {
                    lastFailure = f.reason
                    zip.delete()
                } catch (t: Throwable) {
                    lastFailure = describe(t)
                    zip.delete()
                }
                if (attempt < ATTEMPTS_PER_SOURCE - 1) delay(RETRY_DELAY_MS)
            }
        }
        null
    }

    private fun fetch(source: Source, target: File, onProgress: (Progress) -> Unit) {
        val existing = if (target.isFile) target.length() else 0L
        val request = Request.Builder()
            .url(source.url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/zip,application/octet-stream,*/*")
            .apply { if (existing > 0) header("Range", "bytes=$existing-") }
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code == 416) {
                target.delete()
                throw Failure("la descarga anterior quedó dañada")
            }
            if (!response.isSuccessful) throw Failure("el servidor respondió HTTP ${response.code}")
            val body = response.body ?: throw Failure("el servidor no envió datos")
            val append = existing > 0 && response.code == 206
            val start = if (append) existing else 0L
            if (!append) target.delete()
            val total = body.contentLength().takeIf { it > 0 }?.plus(start) ?: -1L
            body.byteStream().use { input ->
                FileOutputStream(target, append).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = start
                    var lastPercent = -1
                    onProgress(Progress("Descargando modelo de voz", 0))
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        done += read
                        if (total > 0) {
                            val percent = ((done * 100) / total).toInt()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(Progress("Descargando modelo de voz", percent))
                            }
                        }
                    }
                }
            }
            if (total > 0 && target.length() != total) {
                throw Failure("la descarga quedó incompleta")
            }
        }
    }

    private fun unzip(zip: File, into: File): File? {
        val archive = try {
            ZipFile(zip)
        } catch (t: Throwable) {
            throw Failure("el archivo descargado está dañado")
        }
        archive.use {
            val entries = it.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.name.contains("..")) continue
                val out = File(into, entry.name)
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    it.getInputStream(entry).use { input ->
                        out.outputStream().use { output -> input.copyTo(output) }
                    }
                }
            }
        }
        return into.listFiles()?.firstOrNull { isModelDir(it) }
    }

    private fun hasFreeSpace(): Boolean {
        val stats = StatFs(context.filesDir.absolutePath)
        return stats.availableBytes >= REQUIRED_FREE_BYTES
    }

    companion object {
        /** Modelo pequeño en español, ideal para móviles y con licencia Apache 2.0. */
        const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip"
        const val MODEL_LABEL = "Vosk · español pequeño (~40 MB)"

        private const val USER_AGENT = "DCM-JARVIS/1.0 (Android)"
        private const val ATTEMPTS_PER_SOURCE = 2
        private const val RETRY_DELAY_MS = 1_500L
        private const val REQUIRED_FREE_BYTES = 120L * 1024 * 1024

        /** Espejo del mismo ZIP: el servidor oficial rechaza algunas descargas. */
        const val MODEL_MIRROR_URL =
            "https://huggingface.co/csukuangfj/vosk-models/resolve/main/asr/es/vosk-model-small-es-0.42.zip"

        val SOURCES = listOf(
            Source("servidor oficial", MODEL_URL),
            Source("espejo", MODEL_MIRROR_URL)
        )

        /** El modelo Vosk es válido cuando trae el acústico y la configuración. */
        fun isModelDir(dir: File): Boolean =
            dir.isDirectory &&
                File(dir, "am").isDirectory &&
                File(dir, "conf").isDirectory

        fun describe(t: Throwable): String = when (t) {
            is UnknownHostException -> "sin conexión a internet"
            is SocketTimeoutException -> "la conexión se agotó"
            is IOException -> "se cortó la conexión"
            else -> t.message?.takeIf { it.isNotBlank() } ?: "error inesperado"
        }
    }
}
