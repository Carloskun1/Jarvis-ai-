package com.dcm.jarvis.domain.command

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {

    @Test
    fun `opens app by name without wake word`() {
        val command = CommandParser.parse("Jarvis, abre WhatsApp")
        assertEquals(JarvisCommand.OpenApp("whatsapp"), command)
    }

    @Test
    fun `torch turns on and off`() {
        assertEquals(JarvisCommand.Torch(true), CommandParser.parse("Jarvis, enciende la linterna"))
        assertEquals(JarvisCommand.Torch(false), CommandParser.parse("Jarvis, apaga la linterna"))
    }

    @Test
    fun `time query is local`() {
        assertEquals(JarvisCommand.TellTime, CommandParser.parse("dime la hora"))
    }

    @Test
    fun `call requires confirmation`() {
        val command = CommandParser.parse("Jarvis, llama a mamá")
        assertTrue(command is JarvisCommand.CallContact)
        assertEquals("mama", (command as JarvisCommand.CallContact).contactName)
        assertTrue(command.requiresConfirmation)
    }

    @Test
    fun `message splits contact and text`() {
        val command = CommandParser.parse("Jarvis, envía un mensaje a Luis diciendo llego tarde")
        assertTrue(command is JarvisCommand.SendMessage)
        command as JarvisCommand.SendMessage
        assertEquals("luis", command.contactName)
        assertEquals("llego tarde", command.message)
        assertTrue(command.requiresConfirmation)
    }

    @Test
    fun `camera is not confused with opening an app`() {
        assertEquals(JarvisCommand.OpenCamera, CommandParser.parse("abre la cámara"))
    }

    @Test
    fun `location query`() {
        assertEquals(JarvisCommand.ReportLocation, CommandParser.parse("Jarvis, ¿dónde estoy?"))
    }

    @Test
    fun `web search extracts the query`() {
        val command = CommandParser.parse("busca en internet recetas de tortilla")
        assertTrue(command is JarvisCommand.WebSearch)
        assertEquals("recetas de tortilla", (command as JarvisCommand.WebSearch).query)
    }

    @Test
    fun `plain conversation is not a command`() {
        assertEquals(JarvisCommand.None, CommandParser.parse("explícame la teoría de cuerdas"))
    }

    @Test
    fun `normalization removes accents and punctuation`() {
        assertEquals("que hora es", CommandParser.normalize("¿Qué hora es?"))
    }

    @Test
    fun `wake word plus volume control maps to a volume command`() {
        assertEquals(JarvisCommand.AdjustVolume(raise = true), CommandParser.parse("Jarvis, sube el volumen"))
        assertEquals(JarvisCommand.AdjustVolume(raise = false), CommandParser.parse("Jarvis, baja el volumen"))
    }

    @Test
    fun `pausing the music after the wake word is a media control`() {
        assertEquals(JarvisCommand.PauseMusic, CommandParser.parse("Jarvis, pausa la música"))
    }

    @Test
    fun `lowering the music is a volume command, not silence`() {
        assertEquals(JarvisCommand.AdjustVolume(raise = false), CommandParser.parse("baja la música"))
        assertEquals(JarvisCommand.StopSpeaking, CommandParser.parse("Jarvis, silencio"))
    }
}
