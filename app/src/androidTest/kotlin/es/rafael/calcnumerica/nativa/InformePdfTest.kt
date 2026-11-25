package es.rafael.calcnumerica.nativa

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.plot.Graficos2D
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Vista
import es.rafael.calcnumerica.nativa.informes.ConstructorInforme
import es.rafael.calcnumerica.nativa.informes.DatosInforme
import es.rafael.calcnumerica.nativa.informes.EscritorPdf
import es.rafael.calcnumerica.nativa.informes.TextosInforme
import es.rafael.calcnumerica.nativa.ui.componentes.ResultadoCard
import es.rafael.calcnumerica.nativa.ui.theme.CalculadoraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Inflater

/**
 * El informe PDF real (SPEC §15), generado con `PdfDocument` en el dispositivo y leído de vuelta con `PdfRenderer`: tamaño A4, una tabla
 * de 500 filas repartida en páginas, gráficas VECTORIALES (ningún mapa de bits en el archivo) y el texto con ñ y acentos (sus letras están
 * en las tablas ToUnicode de las fuentes incrustadas, que es lo que permite buscar y copiar el texto del PDF).
 */
@RunWith(AndroidJUnit4::class)
class InformePdfTest {
    @get:Rule
    val regla = createComposeRule()

    private val contexto = InstrumentationRegistry.getInstrumentation().targetContext
    private val ESPECIALES = "ñÑáéíóúÁÉÍÓÚüÜ¿¡"

    private fun modelo500(): es.rafael.calcnumerica.nativa.informes.ModeloInforme {
        val traza = Traza(listOf("k", "xₖ", "f(xₖ)", "|Δ|"), List(500) { k -> doubleArrayOf(k.toDouble(), 1.0 + k / 7.0, Math.sin(k.toDouble()), 1.0 / (k + 1)) })
        val r = Resultado.exito(
            Valor.Escalar(2.0945514815423265), CriterioParada.ToleranciaAbsoluta(1e-12), MetodoId.BRENT, iteraciones = 500, evaluaciones = 501,
            avisos = listOf(Aviso(CodigoAviso.GENERAL, "Año de señales: acción, cigüeña, ¿qué? ¡sí! ÁÉÍÓÚ Ñ Ü")), traza = traza,
        )
        val xs = DoubleArray(400) { -5.0 + it * 10.0 / 399 }
        val escena = Graficos2D.escena(listOf(Polilinea(xs, DoubleArray(400) { Math.sin(xs[it]) }, Graficos2D.color(0), 2f)), Vista(-5.0, 5.0, -1.5, 1.5))
        val datos = DatosInforme(R.string.mod_raices, listOf(R.string.rz_campo_funcion to "ñandú(x) = x^3 - 2*x - 5 · ÁÉÍÓÚ ¿¡"), listOf(R.string.rz_grafica_funcion to escena))
        return ConstructorInforme.construir(r, 1234, datos, TextosInforme.deRecursos(contexto.resources), "11/11/2026 12:00")
    }

    private fun aArchivo(bytes: ByteArray): File = File(contexto.cacheDir, "informe_prueba.pdf").also { it.writeBytes(bytes) }

    /** El contenido de los flujos comprimidos (FlateDecode) del PDF, descomprimido y como texto Latin-1. */
    private fun flujos(bytes: ByteArray): List<String> {
        val texto = String(bytes, Charsets.ISO_8859_1)
        val salida = ArrayList<String>()
        var desde = 0
        while (true) {
            val i = texto.indexOf("stream", desde).takeIf { it >= 0 } ?: break
            if (i >= 3 && texto.startsWith("end", i - 3)) { desde = i + 6; continue }
            var inicio = i + 6
            if (texto.startsWith("\r\n", inicio)) inicio += 2 else if (texto.startsWith("\n", inicio)) inicio += 1
            val fin = texto.indexOf("endstream", inicio).takeIf { it >= 0 } ?: break
            val inf = Inflater()
            inf.setInput(bytes, inicio, fin - inicio)
            val buf = ByteArray(64 * 1024)
            val out = ByteArrayOutputStream()
            try {
                while (!inf.finished()) {
                    val n = inf.inflate(buf)
                    if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break
                    out.write(buf, 0, n)
                }
                salida.add(String(out.toByteArray(), Charsets.ISO_8859_1))
            } catch (e: java.util.zip.DataFormatException) {
                // un flujo sin comprimir (o con otro filtro): se toma tal cual
                salida.add(texto.substring(inicio, fin))
            } finally {
                inf.end()
            }
            desde = fin + 9
        }
        return salida
    }

    /** Un texto UTF-16 en hexadecimal («00F1», o un par sustituto) como sus puntos de código. */
    private fun hexACodigos(h: String): List<Int> {
        val unidades = h.chunked(4).map { it.toInt(16) }
        return String(CharArray(unidades.size) { unidades[it].toChar() }).codePoints().toArray().toList()
    }

    /** Los caracteres que las tablas ToUnicode (bfchar y bfrange) asignan a algún glifo. */
    private fun caracteresMapeados(flujos: List<String>): Set<Int> {
        val cps = HashSet<Int>()
        for (f in flujos.filter { "begincmap" in it }) {
            Regex("beginbfchar(.*?)endbfchar", RegexOption.DOT_MATCHES_ALL).findAll(f).forEach { bloque ->
                Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>").findAll(bloque.groupValues[1]).forEach { cps.addAll(hexACodigos(it.groupValues[2])) }
            }
            Regex("beginbfrange(.*?)endbfrange", RegexOption.DOT_MATCHES_ALL).findAll(f).forEach { bloque ->
                Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>").findAll(bloque.groupValues[1]).forEach { m ->
                    val a = m.groupValues[1].toInt(16)
                    val b = m.groupValues[2].toInt(16)
                    val c = m.groupValues[3].toInt(16)
                    for (k in 0..(b - a)) cps.add(c + k)
                }
                // rangos con lista: <a> <b> [<u1> <u2> …]
                Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*\\[([^]]*)]").findAll(bloque.groupValues[1]).forEach { m ->
                    Regex("<([0-9A-Fa-f]+)>").findAll(m.groupValues[3]).forEach { cps.addAll(hexACodigos(it.groupValues[1])) }
                }
            }
        }
        return cps
    }

    @Test
    fun informeConTablaDe500FilasEsA4YSeRepartePorPaginas() {
        val salida = ByteArrayOutputStream()
        val paginas = EscritorPdf.escribir(modelo500(), salida)
        val bytes = salida.toByteArray()
        assertEquals("%PDF-", String(bytes, 0, 5, Charsets.ISO_8859_1))
        assertTrue("500 filas en $paginas páginas", paginas >= 9)
        val fd = ParcelFileDescriptor.open(aArchivo(bytes), ParcelFileDescriptor.MODE_READ_ONLY)
        val pdf = PdfRenderer(fd)
        try {
            assertEquals(paginas, pdf.pageCount)
            for (i in 0 until pdf.pageCount) {
                val p = pdf.openPage(i)
                assertEquals("ancho A4 en puntos", 595, p.width)
                assertEquals("alto A4 en puntos", 842, p.height)
                p.close()
            }
            // la primera página tiene texto dibujado (no está en blanco)
            val p = pdf.openPage(0)
            val bmp = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE)
            p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            p.close()
            var oscuros = 0
            for (y in 0 until bmp.height step 2) for (x in 0 until bmp.width step 2) if (Color.red(bmp.getPixel(x, y)) < 100) oscuros++
            bmp.recycle()
            assertTrue("página 1 casi vacía ($oscuros píxeles oscuros)", oscuros > 500)
        } finally {
            pdf.close()
            fd.close()
        }
    }

    @Test
    fun lasGraficasSonVectorialesSinMapasDeBits() {
        val bytes = EscritorPdf.bytes(modelo500())
        val texto = String(bytes, Charsets.ISO_8859_1)
        assertFalse("el PDF contiene una imagen", Regex("/Subtype\\s*/Image").containsMatchIn(texto))
        val contenidos = flujos(bytes)
        assertFalse("un flujo contiene una imagen", contenidos.any { Regex("/Subtype\\s*/Image").containsMatchIn(it) })
        // la curva de 400 puntos está como trazos: cientos de operadores «l» (lineto) en algún flujo de contenido
        val lineas = contenidos.maxOf { Regex("[-0-9.]+ [-0-9.]+ l\\b").findAll(it).count() }
        assertTrue("la gráfica no está como trazos ($lineas segmentos)", lineas >= 300)
    }

    @Test
    fun elTextoConEnesYAcentosQuedaEnElPdf() {
        val mapeados = caracteresMapeados(flujos(EscritorPdf.bytes(modelo500())))
        assertTrue("no se encontró ninguna tabla ToUnicode", mapeados.isNotEmpty())
        for (ch in ESPECIALES) assertTrue("falta «$ch» en el texto del PDF", ch.code in mapeados)
        for (ch in "Raíces de ecuaciones") assertTrue("falta «$ch» del título", ch.code in mapeados || ch == ' ')
    }

    @Test
    fun laTarjetaDeResultadoTieneElBotonDeInforme() {
        regla.setContent {
            CalculadoraTheme {
                ResultadoCard(Resultado.exito(Valor.Escalar(1.0), CriterioParada.MetodoDirecto, MetodoId.EVALUAR_EXPRESION), duracionMs = null, sufijo = "_t")
            }
        }
        regla.onNodeWithTag("boton_pdf_t").assertIsDisplayed()
    }

    @Test
    fun elPdfDelCuadernoLlevaTodasLasCeldasYLasGraficasEnVectorial() {
        // fase 27I: un cuaderno con expresión, gráfica, método y nota
        val cu = es.rafael.calcnumerica.core.notebook.Cuaderno()
        val fuentes = listOf(
            es.rafael.calcnumerica.core.notebook.CeldaFuente(1, es.rafael.calcnumerica.core.notebook.TipoCelda.EXPRESION, "a = 2"),
            es.rafael.calcnumerica.core.notebook.CeldaFuente(2, es.rafael.calcnumerica.core.notebook.TipoCelda.GRAFICA, "a*sin(x); x^2/4; [-3, 3]"),
            es.rafael.calcnumerica.core.notebook.CeldaFuente(3, es.rafael.calcnumerica.core.notebook.TipoCelda.METODO, "r = raiz(x^2 - a, 0, 2)"),
            es.rafael.calcnumerica.core.notebook.CeldaFuente(4, es.rafael.calcnumerica.core.notebook.TipoCelda.NOTA, "Conclusión: ñandú"),
        )
        cu.sincronizar(fuentes)
        cu.recalcular()
        val celdas = fuentes.map { es.rafael.calcnumerica.nativa.ui.cuaderno.CeldaVista(it.id, it.tipo, it.texto, cu.estados[it.id]) }
        val modelo = es.rafael.calcnumerica.nativa.informes.InformeCuaderno.modelo(celdas, es.rafael.calcnumerica.nativa.informes.TextosInforme.deRecursos(contexto.resources), "hoy")
        val bytes = EscritorPdf.bytes(modelo)
        val texto = String(bytes, Charsets.ISO_8859_1)
        assertFalse("el PDF contiene una imagen", Regex("/Subtype\\s*/Image").containsMatchIn(texto))
        val contenidos = flujos(bytes)
        val lineas = contenidos.maxOf { Regex("[-0-9.]+ [-0-9.]+ l\\b").findAll(it).count() }
        assertTrue("la gráfica no está como trazos ($lineas segmentos)", lineas >= 100)
        val mapeados = caracteresMapeados(contenidos)
        assertTrue("falta la ñ de la nota", 'ñ'.code in mapeados)
    }
}
