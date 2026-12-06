package es.rafael.calcnumerica.nativa.informes

import es.rafael.calcnumerica.nativa.ui.graficos.RenderizadorEscena
import es.rafael.calcnumerica.nativa.ui.graficos.TemaGrafico
import org.apache.fontbox.ttf.TTFParser
import org.apache.fontbox.ttf.TrueTypeFont
import org.apache.pdfbox.io.RandomAccessReadBuffer
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType0Font
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.ByteArrayOutputStream
import java.io.OutputStream

/**
 * Las tres letras del informe en ordenador, INCRUSTADAS en el PDF (solo los caracteres usados) para que se vea igual en cualquier equipo:
 * DejaVu Sans, DejaVu Sans Bold y DejaVu Sans Mono (licencia Bitstream Vera, libre; `resources/fuentes-pdf`), que cubren los símbolos
 * matemáticos de la app (λ, ∫, √, ≈, ‖, subíndices…). Un carácter que la letra pedida no tiene se toma de DejaVu Sans; si tampoco está
 * ahí, se escribe «?» en vez de fallar. Mide con las mismas letras con que se dibuja, así que la maquetación cuadra.
 */
internal class LetrasPdfEscritorio(documento: PDDocument) {
    private class Letra(val ttf: TrueTypeFont, val pdf: PDType0Font) {
        private val cmap = ttf.getUnicodeCmapLookup()
        fun tiene(cp: Int) = cmap.getGlyphId(cp) != 0
    }

    /** Lee [archivo] dos veces: la copia de PDFBox (que hace el subconjunto al guardar) y la nuestra, para saber qué caracteres tiene. */
    private fun cargar(documento: PDDocument, archivo: String): Letra {
        val bytes = LetrasPdfEscritorio::class.java.getResourceAsStream("/fuentes-pdf/$archivo")!!.use { it.readBytes() }
        val pdf = PDType0Font.load(documento, TTFParser().parse(RandomAccessReadBuffer(bytes)), true)
        return Letra(TTFParser().parse(RandomAccessReadBuffer(bytes)), pdf)
    }

    private val normal = cargar(documento, "DejaVuSans.ttf")
    private val negrita = cargar(documento, "DejaVuSans-Bold.ttf")
    private val mono = cargar(documento, "DejaVuSansMono.ttf")

    private fun letra(fuente: Fuente) = when (fuente) {
        Fuente.NORMAL -> normal
        Fuente.NEGRITA -> negrita
        Fuente.MONO -> mono
    }

    /** Un trozo de texto que se escribe entero con la misma letra. */
    class Tramo(val letra: PDType0Font, val texto: String)

    /** Parte [texto] en tramos según qué letra tiene cada carácter (la pedida, si no DejaVu Sans, si no «?» con la pedida). */
    fun tramos(texto: String, fuente: Fuente): List<Tramo> {
        val principal = letra(fuente)
        val tramos = mutableListOf<Tramo>()
        var actual: Letra? = null
        val trozo = StringBuilder()
        fun cerrar() {
            if (trozo.isNotEmpty()) tramos.add(Tramo(actual!!.pdf, trozo.toString()))
            trozo.clear()
        }
        var i = 0
        while (i < texto.length) {
            val cp = texto.codePointAt(i)
            i += Character.charCount(cp)
            val c = if (cp == '\t'.code) ' '.code else cp
            if (Character.isISOControl(c)) continue
            val (l, escrito) = when {
                principal.tiene(c) -> principal to c
                normal.tiene(c) -> normal to c
                else -> principal to '?'.code
            }
            if (l !== actual) {
                cerrar()
                actual = l
            }
            trozo.appendCodePoint(escrito)
        }
        cerrar()
        return tramos
    }

    /** El ancho de [texto] en puntos con la letra [fuente] de cuerpo [tamano] (los anchos de la fuente vienen en milésimas del cuerpo). */
    fun ancho(texto: String, tamano: Float, fuente: Fuente): Float =
        tramos(texto, fuente).sumOf { it.letra.getStringWidth(it.texto).toDouble() }.toFloat() / 1000f * tamano

    val medidor = Medidor { texto, tamano, fuente -> ancho(texto, tamano, fuente) }
}

/**
 * Escribe un [ModeloInforme] como PDF en ordenador con Apache PDFBox: el MISMO [MaquetadorPdf] que en Android reparte el informe en páginas
 * (midiendo con las letras incrustadas, [LetrasPdfEscritorio]) y aquí se ejecutan sus operaciones. El texto y las líneas son vectoriales; las
 * gráficas, el mismo [RenderizadorEscena] de la pantalla dibujado como imagen a [ESCALA_GRAFICO] píxeles por punto (288 ppp, calidad de
 * impresión), porque el Skia de escritorio no escribe PDF. [comprobar] se llama entre páginas (para cancelar).
 */
object EscritorPdf {
    /** Píxeles de la imagen de una gráfica por cada punto de la página (4 → 288 ppp). */
    private const val ESCALA_GRAFICO = 4

    fun escribir(modelo: ModeloInforme, salida: OutputStream, formato: FormatoPagina = FormatoPagina.A4, comprobar: () -> Unit = {}): Int {
        PDDocument().use { documento ->
            val letras = LetrasPdfEscritorio(documento)
            val paginas = MaquetadorPdf.maquetar(modelo, letras.medidor, formato)
            for (p in paginas) {
                comprobar()
                val pagina = PDPage(PDRectangle(formato.ancho, formato.alto))
                documento.addPage(pagina)
                PDPageContentStream(documento, pagina).use { lienzo ->
                    for (op in p.operaciones) dibujar(documento, lienzo, letras, op, formato.alto)
                }
            }
            documento.save(salida)
            return paginas.size
        }
    }

    fun bytes(modelo: ModeloInforme, formato: FormatoPagina = FormatoPagina.A4): ByteArray =
        ByteArrayOutputStream().also { escribir(modelo, it, formato) }.toByteArray()

    /** Una operación de la maquetación sobre la página (la maquetación mide [alto] hacia abajo desde arriba; el PDF, hacia arriba desde abajo). */
    private fun dibujar(documento: PDDocument, lienzo: PDPageContentStream, letras: LetrasPdfEscritorio, op: Operacion, alto: Float) {
        when (op) {
            is OpTexto -> {
                lienzo.setNonStrokingColor(color(op.color))
                var x = op.x
                for (t in letras.tramos(op.texto, op.fuente)) {
                    lienzo.beginText()
                    lienzo.setFont(t.letra, op.tamano)
                    lienzo.newLineAtOffset(x, alto - op.y)
                    lienzo.showText(t.texto)
                    lienzo.endText()
                    x += t.letra.getStringWidth(t.texto) / 1000f * op.tamano
                }
            }
            is OpLinea -> {
                lienzo.setStrokingColor(color(op.color))
                lienzo.setLineWidth(op.grosor)
                lienzo.moveTo(op.x1, alto - op.y1)
                lienzo.lineTo(op.x2, alto - op.y2)
                lienzo.stroke()
            }
            is OpRect -> {
                lienzo.setNonStrokingColor(color(op.color))
                lienzo.addRect(op.izquierda, alto - op.abajo, op.derecha - op.izquierda, op.abajo - op.arriba)
                lienzo.fill()
            }
            is OpGrafico -> {
                val png = RenderizadorEscena.png(
                    op.escena,
                    (op.ancho * ESCALA_GRAFICO).toInt(),
                    (op.alto * ESCALA_GRAFICO).toInt(),
                    EscenaEnPdf.DENSIDAD * ESCALA_GRAFICO,
                    TemaGrafico.Claro,
                )
                val imagen = PDImageXObject.createFromByteArray(documento, png, "grafico.png")
                lienzo.drawImage(imagen, op.izquierda, alto - op.arriba - op.alto, op.ancho, op.alto)
            }
        }
    }

    /** Un color ARGB de la maquetación como color RGB de AWT (el informe no usa transparencias). */
    private fun color(argb: Int) = java.awt.Color(argb and 0xFFFFFF)
}

/** La densidad de las gráficas del informe, la misma que en Android: el texto de los ejes mide ≈ 8 pt. */
internal object EscenaEnPdf {
    const val DENSIDAD = 0.75f
}
