package es.rafael.calcnumerica.nativa.informes

import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * El informe PDF en ordenador (Apache PDFBox): el mismo [MaquetadorPdf] que en Android, con letras incrustadas que cubren los símbolos
 * matemáticos (λ, ∫, √, ≈, subíndices…), la gráfica como imagen y un PDF que se vuelve a abrir y se lee con el texto intacto.
 */
class EscritorPdfEscritorioTest {
    private val escena = PlotScene(listOf(Polilinea(doubleArrayOf(0.0, 1.0, 2.0), doubleArrayOf(0.0, 1.0, 0.5), 0xFF1565C0.toInt())))

    private fun modelo(bloques: List<BloqueInforme>) = ModeloInforme("Raíces: λ₁ ≈ 0,5", "∫₀¹ √x dx = 2/3", "Calculadora numérica", bloques)

    private fun leer(bytes: ByteArray) = Loader.loadPDF(bytes)

    @Test
    fun `el PDF se abre y conserva el texto con símbolos matemáticos`() {
        val m = modelo(
            listOf(
                BloqueInforme.Seccion("Resultado"),
                BloqueInforme.Datos(listOf("x₀" to "1,000000e-8", "‖r‖₂" to "≤ 1e-12")),
                BloqueInforme.Parrafo("año, función, ñandú: Σ aᵢ·bᵢ ≠ ∞", EstiloTexto.NUMERICO),
            ),
        )
        val salida = ByteArrayOutputStream()
        val paginas = EscritorPdf.escribir(m, salida)
        leer(salida.toByteArray()).use { doc ->
            assertEquals(paginas, doc.numberOfPages)
            val texto = PDFTextStripper().getText(doc)
            for (s in listOf("Raíces", "λ₁ ≈ 0,5", "∫₀¹ √x dx", "x₀", "‖r‖₂", "≤ 1e-12", "ñandú", "Página 1 de 1",
                // en la monoespaciada el maquetador común (el de Android) escribe los índices planos: aᵢ → a_i
                "Σ a_i·b_i ≠ ∞")) {
                assertTrue(s in texto, "falta «$s» en:\n$texto")
            }
        }
    }

    @Test
    fun `un informe completo se guarda para revisarlo a ojo`() {
        val xs = DoubleArray(200) { it * 0.05 }
        val seno = PlotScene(listOf(Polilinea(xs, DoubleArray(200) { kotlin.math.sin(xs[it]) }, 0xFF1565C0.toInt())))
        val m = modelo(
            listOf(
                BloqueInforme.Seccion("Datos del problema"),
                BloqueInforme.Datos(listOf("f(x)" to "sin(x) − x/2", "Intervalo" to "[1, 3]", "Tolerancia" to "1e-12")),
                BloqueInforme.Seccion("Resultado"),
                BloqueInforme.Parrafo("x* = 1,895494267033981", EstiloTexto.NUMERICO),
                BloqueInforme.Parrafo("Convergencia cuadrática: |eₖ₊₁| ≈ C·|eₖ|²", EstiloTexto.NORMAL),
                BloqueInforme.Parrafo("Aviso: la derivada es pequeña cerca de x = π/3", EstiloTexto.AVISO),
                BloqueInforme.Tabla(listOf("k", "xₖ", "|f(xₖ)|"), (0..5).map { listOf("$it", "1,8${it}", "1e-${it * 2}") }, "Iteraciones"),
                BloqueInforme.Grafico(seno, "y = sin(x)"),
            ),
        )
        val archivo = java.io.File("build/capturas/informe-prueba.pdf").apply { parentFile.mkdirs() }
        archivo.outputStream().use { EscritorPdf.escribir(m, it) }
        assertTrue(archivo.length() > 0)
    }

    @Test
    fun `la página es A4`() {
        leer(EscritorPdf.bytes(modelo(listOf(BloqueInforme.Parrafo("hola"))))).use { doc ->
            val caja = doc.getPage(0).mediaBox
            assertEquals(595f, caja.width, 0.5f)
            assertEquals(842f, caja.height, 0.5f)
        }
    }

    @Test
    fun `la gráfica va como imagen en la página`() {
        leer(EscritorPdf.bytes(modelo(listOf(BloqueInforme.Grafico(escena, "f(x)"))))).use { doc ->
            val recursos = doc.getPage(0).resources
            val imagenes = recursos.xObjectNames.map { recursos.getXObject(it) }.filterIsInstance<PDImageXObject>()
            assertEquals(1, imagenes.size)
            // con resolución de impresión (más de 200 ppp sobre el ancho útil de la página)
            assertTrue(imagenes[0].width > 499 * 200 / 72, "ancho ${imagenes[0].width}")
        }
    }

    @Test
    fun `un carácter que ninguna letra tiene no rompe el informe`() {
        // un emoji y un carácter de uso privado: se cambian por «?» en vez de lanzar una excepción
        leer(EscritorPdf.bytes(modelo(listOf(BloqueInforme.Parrafo("antes 😀  después"))))).use { doc ->
            val texto = PDFTextStripper().getText(doc)
            assertTrue("antes" in texto && "después" in texto, texto)
        }
    }

    @Test
    fun `una tabla larga ocupa varias páginas`() {
        val filas = (1..200).map { listOf("$it", "${it * 0.5}") }
        leer(EscritorPdf.bytes(modelo(listOf(BloqueInforme.Tabla(listOf("i", "xᵢ"), filas))))).use { doc ->
            assertTrue(doc.numberOfPages >= 3, "${doc.numberOfPages} páginas")
            assertTrue("Página 3 de ${doc.numberOfPages}" in PDFTextStripper().getText(doc))
        }
    }

    @Test
    fun `el ancho medido coincide con la letra incrustada`() {
        // lo que mide el maquetador es lo que ocupa en la página: «MMMM» en negrita es más ancho que «iiii»
        org.apache.pdfbox.pdmodel.PDDocument().use { d ->
            val l = LetrasPdfEscritorio(d)
            assertTrue(l.ancho("MMMM", 10f, Fuente.NEGRITA) > l.ancho("iiii", 10f, Fuente.NEGRITA))
            // en monoespaciada todos los caracteres miden igual
            assertEquals(l.ancho("MMMM", 10f, Fuente.MONO), l.ancho("iiii", 10f, Fuente.MONO), 0.01f)
            assertEquals(2f * l.ancho("ab", 9f, Fuente.NORMAL), l.ancho("abab", 9f, Fuente.NORMAL), 0.01f)
        }
    }
}
