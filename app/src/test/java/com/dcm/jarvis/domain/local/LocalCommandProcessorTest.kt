package com.dcm.jarvis.domain.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalCommandProcessorTest {

    @Test
    fun `opens installed apps by name without wake word`() {
        assertEquals(LocalCommand.OpenApp("whatsapp"), LocalCommandProcessor.process("Jarvis, abre WhatsApp"))
        assertEquals(LocalCommand.OpenApp("youtube"), LocalCommandProcessor.process("abre YouTube"))
    }

    @Test
    fun `torch turns on and off`() {
        assertEquals(LocalCommand.Torch(true), LocalCommandProcessor.process("Jarvis, enciende la linterna"))
        assertEquals(LocalCommand.Torch(false), LocalCommandProcessor.process("Jarvis, apaga la linterna"))
    }

    @Test
    fun `time and date are answered locally`() {
        assertEquals(LocalCommand.TellTime, LocalCommandProcessor.process("dime la hora"))
        assertEquals(LocalCommand.TellDate, LocalCommandProcessor.process("¿Qué día es hoy?"))
        assertEquals(LocalCommand.TellDate, LocalCommandProcessor.process("dime la fecha"))
    }

    @Test
    fun `battery level is a local query`() {
        assertEquals(LocalCommand.BatteryStatus, LocalCommandProcessor.process("¿Cuánta batería tengo?"))
        assertEquals(LocalCommand.BatteryStatus, LocalCommandProcessor.process("cómo está la batería"))
    }

    @Test
    fun `connectivity is a local query and not a web search`() {
        assertEquals(LocalCommand.ConnectivityStatus, LocalCommandProcessor.process("¿Tengo internet?"))
        assertEquals(LocalCommand.ConnectivityStatus, LocalCommandProcessor.process("estado de la conexión"))
        assertEquals(LocalCommand.ConnectivityStatus, LocalCommandProcessor.process("¿Estoy conectado?"))
    }

    @Test
    fun `call requires confirmation`() {
        val command = LocalCommandProcessor.process("Jarvis, llama a mamá")
        assertTrue(command is LocalCommand.CallContact)
        assertEquals("mama", (command as LocalCommand.CallContact).contactName)
        assertTrue(command.requiresConfirmation)
    }

    @Test
    fun `message splits contact and text`() {
        val command = LocalCommandProcessor.process("Jarvis, envía un mensaje a Luis diciendo llego tarde")
        assertTrue(command is LocalCommand.SendMessage)
        command as LocalCommand.SendMessage
        assertEquals("luis", command.contactName)
        assertEquals("llego tarde", command.message)
        assertTrue(command.requiresConfirmation)
    }

    @Test
    fun `preparing a message without text still targets the contact`() {
        val command = LocalCommandProcessor.process("prepara un mensaje a Luis")
        assertEquals(LocalCommand.SendMessage("luis", ""), command)
    }

    @Test
    fun `camera is not confused with opening an app`() {
        assertEquals(LocalCommand.OpenCamera, LocalCommandProcessor.process("abre la cámara"))
    }

    @Test
    fun `location query`() {
        assertEquals(LocalCommand.ReportLocation, LocalCommandProcessor.process("Jarvis, ¿dónde estoy?"))
    }

    @Test
    fun `web search extracts the query`() {
        val command = LocalCommandProcessor.process("busca en internet recetas de tortilla")
        assertTrue(command is LocalCommand.WebSearch)
        assertEquals("recetas de tortilla", (command as LocalCommand.WebSearch).query)
    }

    @Test
    fun `plain conversation is not a local command`() {
        assertEquals(LocalCommand.Unknown, LocalCommandProcessor.process("explícame la teoría de cuerdas"))
        assertFalse(LocalCommand.Unknown.requiresConfirmation)
    }

    @Test
    fun `normalization removes accents and punctuation`() {
        assertEquals("que hora es", LocalCommandProcessor.normalize("¿Qué hora es?"))
    }

    @Test
    fun `wake word plus volume control maps to a volume command`() {
        assertEquals(LocalCommand.AdjustVolume(raise = true), LocalCommandProcessor.process("Jarvis, sube el volumen"))
        assertEquals(LocalCommand.AdjustVolume(raise = false), LocalCommandProcessor.process("Jarvis, baja el volumen"))
    }

    @Test
    fun `music can be paused and resumed without internet`() {
        assertEquals(LocalCommand.PauseMusic, LocalCommandProcessor.process("Jarvis, pausa la música"))
        assertEquals(LocalCommand.ResumeMusic, LocalCommandProcessor.process("reanuda la música"))
        assertEquals(LocalCommand.ResumeMusic, LocalCommandProcessor.process("dale play"))
    }

    @Test
    fun `lowering the music is a volume command, not silence`() {
        assertEquals(LocalCommand.AdjustVolume(raise = false), LocalCommandProcessor.process("baja la música"))
        assertEquals(LocalCommand.StopSpeaking, LocalCommandProcessor.process("Jarvis, silencio"))
    }

    @Test
    fun `listening mode can be started and stopped by voice`() {
        assertEquals(LocalCommand.StartListening, LocalCommandProcessor.process("inicia el modo escucha"))
        assertEquals(LocalCommand.StopListening, LocalCommandProcessor.process("detén la escucha"))
        assertEquals(LocalCommand.StopListening, LocalCommandProcessor.process("deja de escuchar"))
    }

    @Test
    fun `new conversation is a local command`() {
        assertEquals(LocalCommand.NewConversation, LocalCommandProcessor.process("nueva conversación"))
    }

    @Test
    fun `meaningful battery and connection commands are not swallowed by app opening`() {
        assertEquals(LocalCommand.BatteryStatus, LocalCommandProcessor.process("abre los ajustes y dime la batería"))
    }
}
