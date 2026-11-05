package es.rafael.calcnumerica.nativa

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import es.rafael.calcnumerica.core.expr.ModoAngulo
import es.rafael.calcnumerica.nativa.datos.ExportImportJson
import es.rafael.calcnumerica.nativa.datos.ProyectoExportado
import es.rafael.calcnumerica.nativa.plataforma.ArchivoNoLegible
import es.rafael.calcnumerica.nativa.plataforma.Documentos
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** El camino de leer y escribir por `ContentResolver` (lo que usa el selector de documentos), con un archivo de la app. */
@RunWith(AndroidJUnit4::class)
class DocumentosEnDispositivoTest {
    private val contexto = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val archivo = File(contexto.cacheDir, "documento-prueba.txt")

    @After
    fun limpiar() {
        archivo.delete()
    }

    private val uri get() = Uri.fromFile(archivo)

    @Test
    fun escribirYLeerUnProyectoJsonSinPerderNada() {
        val texto = ExportImportJson.codificar(ProyectoExportado("Mi proyecto ñandú", ModoAngulo.GRADOS, emptyList()))
        Documentos.escribirTexto(contexto.contentResolver, uri, texto)
        val leido = Documentos.leerTexto(contexto.contentResolver, uri)
        assertEquals(texto, leido)
        assertEquals("Mi proyecto ñandú", ExportImportJson.decodificar(leido).nombre)
    }

    @Test
    fun sobrescribirNoDejaRestosDelContenidoAnterior() {
        Documentos.escribirTexto(contexto.contentResolver, uri, "un texto bastante largo que ocupa mucho")
        Documentos.escribirTexto(contexto.contentResolver, uri, "corto")
        assertEquals("corto", Documentos.leerTexto(contexto.contentResolver, uri))
    }

    @Test
    fun unCsvDeExcelEnWindows1252SeLeeConSusAcentos() {
        archivo.writeBytes("año;niño\n1,5;2\n".toByteArray(charset("windows-1252")))
        assertEquals("año;niño\n1,5;2\n", Documentos.leerTexto(contexto.contentResolver, uri))
    }

    @Test
    fun unArchivoMayorQueElLimiteSeRechazaYUnoInexistenteDaUnErrorClaro() {
        archivo.writeBytes(ByteArray(2_000_000))
        val e = assertThrows(ArchivoNoLegible::class.java) { Documentos.leerTexto(contexto.contentResolver, uri, maxBytes = 1_000_000) }
        assertTrue(e.message!!, "demasiado grande" in e.message!!)
        archivo.delete()
        assertThrows(ArchivoNoLegible::class.java) { Documentos.leerTexto(contexto.contentResolver, uri) }
    }
}
