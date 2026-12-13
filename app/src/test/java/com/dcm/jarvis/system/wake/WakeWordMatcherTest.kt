package com.dcm.jarvis.system.wake

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordMatcherTest {

    @Test
    fun `reconoce la palabra exacta en frases normales`() {
        assertTrue(WakeWordMatcher.matches("Jarvis"))
        assertTrue(WakeWordMatcher.matches("oye Jarvis, qué hora es"))
        assertTrue(WakeWordMatcher.matches("buenos días jarvis"))
    }

    @Test
    fun `reconoce variantes que escribe el reconocedor local`() {
        assertTrue(WakeWordMatcher.matches("jarbei"))
        assertTrue(WakeWordMatcher.matches("yavis"))
        assertTrue(WakeWordMatcher.matches("harvis"))
        assertTrue(WakeWordMatcher.matches("jarvis"))
    }

    @Test
    fun `ignora frases sin la palabra clave`() {
        assertFalse(WakeWordMatcher.matches("qué hora es"))
        assertFalse(WakeWordMatcher.matches("ponme música de rock"))
        assertFalse(WakeWordMatcher.matches(""))
        assertFalse(WakeWordMatcher.matches("casa jardín farola"))
    }

    @Test
    fun `normaliza acentos y mayúsculas`() {
        assertTrue(WakeWordMatcher.matches("JÁRVIS"))
        assertTrue(WakeWordMatcher.normalize("Jarvís") == "jarvis")
    }

    @Test
    fun `la sensibilidad alta acepta variantes más flojas`() {
        assertFalse(WakeWordMatcher.matches("jarves", sensitivity = 0.3f))
        assertTrue(WakeWordMatcher.matches("jarves", sensitivity = 0.9f))
    }
}
