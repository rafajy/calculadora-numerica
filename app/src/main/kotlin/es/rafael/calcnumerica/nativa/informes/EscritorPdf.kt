package es.rafael.calcnumerica.nativa.informes

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.graphics.withTranslation
import es.rafael.calcnumerica.nativa.ui.graficos.RenderizadorEscena
import es.rafael.calcnumerica.nativa.ui.graficos.TemaGrafico
import java.io.ByteArrayOutputStream
import java.io.OutputStream

/** Las tres letras del informe como `Paint` (sans, sans negrita y monoespaciada), que miden y dibujan igual. */
internal class LetrasPdf {
    private val normal = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL) }
    private val negrita = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
    private val mono = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE }

    fun paint(fuente: Fuente, tamano: Float): Paint = when (fuente) {
        Fuente.NORMAL -> normal
        Fuente.NEGRITA -> negrita
        Fuente.MONO -> mono
    }.apply { textSize = tamano }

    val medidor = Medidor { texto, tamano, fuente -> paint(fuente, tamano).measureText(texto) }
}

/**
 * Una gráfica en el PDF: el MISMO renderizador que la pantalla y el PNG ([RenderizadorEscena]) dibuja sobre el lienzo de la página, así que
 * las líneas, el texto y los ejes quedan como trazos vectoriales (nada de mapas de bits) y se pueden ampliar sin perder nitidez.
 * [DENSIDAD] = 0,75 hace que el texto de los ejes mida ≈ 8 pt (en el PDF la unidad es el punto, 1/72 de pulgada).
 */
internal object EscenaEnPdf {
    const val DENSIDAD = 0.75f

    fun dibujar(canvas: Canvas, op: OpGrafico) {
        canvas.withTranslation(op.izquierda, op.arriba) {
            RenderizadorEscena.dibujar(this, op.escena, op.ancho, op.alto, DENSIDAD, TemaGrafico.Claro)
        }
    }
}

/**
 * Escribe un [ModeloInforme] como PDF con `android.graphics.pdf.PdfDocument` (sin bibliotecas ni red): maqueta con [MaquetadorPdf] midiendo
 * con las letras reales y ejecuta las operaciones de cada página. Tamaño A4. [comprobar] se llama entre páginas (para cancelar).
 */
object EscritorPdf {
    fun escribir(modelo: ModeloInforme, salida: OutputStream, formato: FormatoPagina = FormatoPagina.A4, comprobar: () -> Unit = {}): Int {
        val letras = LetrasPdf()
        val paginas = MaquetadorPdf.maquetar(modelo, letras.medidor, formato)
        val documento = PdfDocument()
        try {
            val trazo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
            val relleno = Paint().apply { style = Paint.Style.FILL }
            for (p in paginas) {
                comprobar()
                val pagina = documento.startPage(PdfDocument.PageInfo.Builder(formato.ancho.toInt(), formato.alto.toInt(), p.numero).create())
                val canvas = pagina.canvas
                for (op in p.operaciones) {
                    when (op) {
                        is OpTexto -> canvas.drawText(op.texto, op.x, op.y, letras.paint(op.fuente, op.tamano).apply { color = op.color })
                        is OpLinea -> canvas.drawLine(op.x1, op.y1, op.x2, op.y2, trazo.apply { color = op.color; strokeWidth = op.grosor })
                        is OpRect -> canvas.drawRect(op.izquierda, op.arriba, op.derecha, op.abajo, relleno.apply { color = op.color })
                        is OpGrafico -> EscenaEnPdf.dibujar(canvas, op)
                    }
                }
                documento.finishPage(pagina)
            }
            documento.writeTo(salida)
        } finally {
            documento.close()
        }
        return paginas.size
    }

    fun bytes(modelo: ModeloInforme, formato: FormatoPagina = FormatoPagina.A4): ByteArray =
        ByteArrayOutputStream().also { escribir(modelo, it, formato) }.toByteArray()
}
