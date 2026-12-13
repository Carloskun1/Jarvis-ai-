package com.dcm.jarvis.system.wake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.UnknownHostException
import kotlin.io.path.createTempDirectory

class WakeModelManagerTest {

    @Test
    fun `un modelo con am y conf en carpetas es valido`() {
        val dir = createTempDirectory("vosk-model").toFile()
        File(dir, "am").mkdirs()
        File(dir, "conf").mkdirs()

        assertTrue(WakeModelManager.isModelDir(dir))
    }

    @Test
    fun `am como archivo no cuenta como modelo instalado`() {
        val dir = createTempDirectory("vosk-archivo").toFile()
        File(dir, "am").writeText("no es el modelo")
        File(dir, "conf").mkdirs()

        assertFalse(WakeModelManager.isModelDir(dir))
    }

    @Test
    fun `sin conf el modelo esta incompleto`() {
        val dir = createTempDirectory("vosk-incompleto").toFile()
        File(dir, "am").mkdirs()

        assertFalse(WakeModelManager.isModelDir(dir))
    }

    @Test
    fun `hay un espejo https ademas del servidor oficial`() {
        assertEquals(2, WakeModelManager.SOURCES.size)
        assertTrue(WakeModelManager.SOURCES.all { it.url.startsWith("https://") })
        assertTrue(WakeModelManager.SOURCES.map { it.url }.toSet().size == WakeModelManager.SOURCES.size)
    }

    @Test
    fun `el motivo de fallo se explica en espanol`() {
        assertEquals("sin conexión a internet", WakeModelManager.describe(UnknownHostException("bash")))
        assertEquals("mensaje propio", WakeModelManager.describe(IllegalStateException("mensaje propio")))
    }
}
