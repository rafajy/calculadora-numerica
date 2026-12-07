package es.rafael.calcnumerica.nativa.informes

import es.rafael.calcnumerica.nativa.ui.graficos.RenderizadorEscena
import es.rafael.calcnumerica.nativa.ui.graficos.TemaGrafico
import es.rafael.calcnumerica.nativa.web.Fuentes
import es.rafael.calcnumerica.web.pdf.DocumentoPdf
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface

/**
 * Las tres letras del informe en la web (las mismas que en ordenador: DejaVu Sans, Sans Bold y Sans Mono, que cubren los símbolos
 * matemáticos), dentro de un [DocumentoPdf]. Un carácter que la letra pedida no tiene se toma de DejaVu Sans; si tampoco está ahí, «?».
 * Mide con las mismas letras con que se escribe.
 */
internal class LetrasPdfWeb(private val doc: DocumentoPdf) {
    private val normal = doc.letra("DejaVuSans", Fuentes.bytes("DejaVuSans.ttf"))
    private val negrita = doc.letra("DejaVuSans-Bold", Fuentes.bytes("DejaVuSans-Bold.ttf"))
    private val mono = doc.letra("DejaVuSansMono", Fuentes.bytes("DejaVuSansMono.ttf"))

    private fun letra(f: Fuente) = when (f) {
        Fuente.NORMAL -> normal
        Fuente.NEGRITA -> negrita
        Fuente.MONO -> mono
    }

    /** [texto] partido en tramos de la misma letra. */
    fun tramos(texto: String, fuente: Fuente): List<Pair<Int, String>> {
        val principal = letra(fuente)
        val r = ArrayList<Pair<Int, String>>()
        var actual = -1
        val trozo = StringBuilder()
        var i = 0
        while (i < texto.length) {
            val cp = DocumentoPdf.puntoDeCodigo(texto, i)
            i += if (cp > 0xFFFF) 2 else 1
            val c = if (cp == '\t'.code) ' '.code else cp
            if (c < 0x20 || c in 0x7F..0x9F) continue
            val (l, escrito) = when {
                doc.tiene(principal, c) -> principal to c
                doc.tiene(normal, c) -> normal to c
                else -> principal to '?'.code
            }
            if (l != actual) {
                if (trozo.isNotEmpty()) r.add(actual to trozo.toString())
                trozo.clear()
                actual = l
            }
            if (escrito > 0xFFFF) {
                val v = escrito - 0x10000
                trozo.append((0xD800 + (v shr 10)).toChar()).append((0xDC00 + (v and 0x3FF)).toChar())
            } else {
                trozo.append(escrito.toChar())
            }
        }
        if (trozo.isNotEmpty()) r.add(actual to trozo.toString())
        return r
    }

    fun ancho(texto: String, tamano: Float, fuente: Fuente): Float = tramos(texto, fuente).sumOf { (l, t) -> doc.ancho(t, l, tamano).toDouble() }.toFloat()

    val medidor = Medidor { texto, tamano, fuente -> ancho(texto, tamano, fuente) }
}

/**
 * El informe PDF en la web: el MISMO [MaquetadorPdf] que en Android y en ordenador reparte el informe en páginas (midiendo con las letras
 * que se incrustan) y aquí se escriben sus operaciones en un [DocumentoPdf] (PDF escrito a mano, sin bibliotecas). Texto y líneas
 * vectoriales; las gráficas, el mismo renderizador de la pantalla como imagen JPEG a [ESCALA_GRAFICO] píxeles por punto (288 ppp).
 */
object EscritorPdf {
    private const val ESCALA_GRAFICO = 4
    private const val CALIDAD_JPEG = 92

    fun escribir(modelo: ModeloInforme, salida: OutputStream, formato: FormatoPagina = FormatoPagina.A4, comprobar: () -> Unit = {}): Int {
        val doc = DocumentoPdf(formato.ancho, formato.alto)
        val letras = LetrasPdfWeb(doc)
        val paginas = MaquetadorPdf.maquetar(modelo, letras.medidor, formato)
        for (p in paginas) {
            comprobar()
            doc.nuevaPagina()
            for (op in p.operaciones) {
                when (op) {
                    is OpTexto -> {
                        var x = op.x
                        for ((l, t) in letras.tramos(op.texto, op.fuente)) x += doc.texto(x, op.y, t, l, op.tamano, op.color)
                    }
                    is OpLinea -> doc.linea(op.x1, op.y1, op.x2, op.y2, op.grosor, op.color)
                    is OpRect -> doc.rectangulo(op.izquierda, op.arriba, op.derecha, op.abajo, op.color)
                    is OpGrafico -> {
                        val w = (op.ancho * ESCALA_GRAFICO).toInt()
                        val h = (op.alto * ESCALA_GRAFICO).toInt()
                        val superficie = Surface.makeRasterN32Premul(w, h)
                        RenderizadorEscena.dibujar(superficie.canvas, op.escena, w.toFloat(), h.toFloat(), EscenaEnPdf.DENSIDAD * ESCALA_GRAFICO, TemaGrafico.Claro)
                        val jpeg = superficie.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, CALIDAD_JPEG)!!.bytes
                        doc.imagenJpeg(jpeg, w, h, op.izquierda, op.arriba, op.ancho, op.alto)
                    }
                }
            }
        }
        salida.write(doc.bytes())
        return paginas.size
    }

    fun bytes(modelo: ModeloInforme, formato: FormatoPagina = FormatoPagina.A4): ByteArray =
        ByteArrayOutputStream().also { escribir(modelo, it, formato) }.toByteArray()
}

/** La densidad de las gráficas del informe, la misma que en Android: el texto de los ejes mide ≈ 8 pt. */
internal object EscenaEnPdf {
    const val DENSIDAD = 0.75f
}
