package es.rafael.calcnumerica.nativa.plataforma

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class DocumentosTest {
    @Test
    fun `UTF-8 se lee tal cual y se quita el BOM`() {
        assertEquals("año;niño\n1,5;2", Documentos.decodificar("año;niño\n1,5;2".toByteArray(Charsets.UTF_8)))
        assertEquals("x;y", Documentos.decodificar(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "x;y".toByteArray()))
    }

    @Test
    fun `un archivo de Excel en Windows 1252 (ñ y acentos) se decodifica bien`() {
        val bytes = "año;niño;€".toByteArray(charset("windows-1252"))
        assertEquals("año;niño;€", Documentos.decodificar(bytes))
    }

    @Test
    fun `un archivo mayor que el limite se rechaza sin leerlo entero`() {
        val grande = ByteArray(300_000)
        val e = assertThrows(ArchivoNoLegible::class.java) { Documentos.leerLimitado(ByteArrayInputStream(grande), 100_000) }
        assertTrue("demasiado grande" in e.message!!)
        assertEquals("justo en el límite vale", 300_000, Documentos.leerLimitado(ByteArrayInputStream(grande), 300_000).size)
        assertEquals(0, Documentos.leerLimitado(ByteArrayInputStream(ByteArray(0)), 10).size)
    }
}
