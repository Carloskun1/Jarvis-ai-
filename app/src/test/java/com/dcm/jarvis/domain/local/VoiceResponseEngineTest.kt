package com.dcm.jarvis.domain.local

import android.speech.SpeechRecognizer
import com.dcm.jarvis.system.speech.RecognizerErrors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceResponseEngineTest {

    @Test
    fun `fixed phrases keep the documented spanish answers`() {
        assertEquals("A sus órdenes", VoiceResponseEngine.ACKNOWLEDGE)
        assertEquals("Claro, enseguida", VoiceResponseEngine.ON_IT)
        assertEquals("Abriendo aplicación", VoiceResponseEngine.OPENING_APP)
        assertEquals("Subiendo volumen", VoiceResponseEngine.VOLUME_UP)
        assertEquals("Bajando volumen", VoiceResponseEngine.VOLUME_DOWN)
        assertEquals("No he entendido el comando", VoiceResponseEngine.NOT_UNDERSTOOD)
        assertEquals("No tengo conexión a Internet", VoiceResponseEngine.NO_INTERNET)
        assertEquals("Modo de escucha desactivado", VoiceResponseEngine.LISTENING_OFF)
    }

    @Test
    fun `battery phrase includes the real level`() {
        assertEquals("La batería está al 62 por ciento", VoiceResponseEngine.battery(62))
        assertEquals("La batería está al nivel indicado", VoiceResponseEngine.battery(null))
    }

    @Test
    fun `short phrases replace long chat details`() {
        assertEquals(
            VoiceResponseEngine.OPENING_APP,
            VoiceResponseEngine.spokenFor(LocalCommand.OpenApp("whatsapp"), success = true)
        )
        assertEquals(
            VoiceResponseEngine.VOLUME_UP,
            VoiceResponseEngine.spokenFor(LocalCommand.AdjustVolume(raise = true), success = true)
        )
        assertEquals(
            VoiceResponseEngine.LISTENING_OFF,
            VoiceResponseEngine.spokenFor(LocalCommand.StopListening, success = true)
        )
        assertEquals(
            VoiceResponseEngine.NOT_UNDERSTOOD,
            VoiceResponseEngine.spokenFor(LocalCommand.Unknown, success = false)
        )
    }

    @Test
    fun `failed actions keep the detailed message`() {
        assertNull(VoiceResponseEngine.spokenFor(LocalCommand.OpenApp("whatsapp"), success = false))
        assertNull(VoiceResponseEngine.spokenFor(LocalCommand.TellTime, success = true))
    }
}

class RecognizerErrorsTest {

    @Test
    fun `saturated speech service gets its own spanish message`() {
        val message = RecognizerErrors.describe(RecognizerErrors.TOO_MANY_REQUESTS)
        assertEquals("El servicio de voz estaba saturado; espero un momento y vuelvo a escuchar.", message)
    }

    @Test
    fun `saturation waits before opening another session`() {
        assertEquals(4_000L, RecognizerErrors.cooldownMillis(RecognizerErrors.TOO_MANY_REQUESTS))
        assertEquals(2_000L, RecognizerErrors.cooldownMillis(SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
        assertEquals(0L, RecognizerErrors.cooldownMillis(SpeechRecognizer.ERROR_NO_MATCH))
    }

    @Test
    fun `missing permission is not retried`() {
        assertFalse(RecognizerErrors.isRecoverable(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
        assertTrue(RecognizerErrors.isRecoverable(RecognizerErrors.TOO_MANY_REQUESTS))
    }

    @Test
    fun `unknown codes keep the numeric detail`() {
        assertEquals("Error de reconocimiento (99).", RecognizerErrors.describe(99))
    }
}
