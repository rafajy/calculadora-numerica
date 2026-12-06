package es.rafael.calcnumerica.nativa.ui.graficos3d

import es.rafael.calcnumerica.core.plot.Curva3D
import es.rafael.calcnumerica.core.plot.Etiqueta3D
import es.rafael.calcnumerica.core.plot.Flechas3D
import es.rafael.calcnumerica.core.interp.FormulaLegible
import es.rafael.calcnumerica.core.plot.Fotograma3D
import es.rafael.calcnumerica.core.plot.FotogramaCurva3D
import es.rafael.calcnumerica.core.plot.Malla3D
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Superficie3D
import es.rafael.calcnumerica.core.plot.Superficies3D
import es.rafael.calcnumerica.core.plot.Camara
import es.rafael.calcnumerica.nativa.ui.graficos.TemaGrafico
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.jetbrains.skia.VertexMode
import kotlin.math.min

/**
 * Dibuja un fotograma 3D (una superficie o una curva, ya proyectadas y ordenadas en `:core`) sobre un lienzo de Skia: la traducción del
 * renderizador de Android. Los triángulos sombreados van en el orden del pintor con `drawVertices` (colores por vértice).
 */
object RenderizadorTresD {
    private const val SEMIANCHO = 1.95f

    private val letra by lazy { FontMgr.default.matchFamilyStyle("sans-serif", FontStyle.NORMAL) ?: FontMgr.default.legacyMakeTypeface("", FontStyle.NORMAL)!! }

    fun dibujar(
        canvas: Canvas, superficie: Fotograma3D?, curva: FotogramaCurva3D?, ancho: Float, alto: Float, densidad: Float, tema: TemaGrafico,
        formato: (Double) -> String,
    ) {
        canvas.save()
        canvas.clipRect(Rect.makeLTRB(0f, 0f, ancho, alto), ClipMode.INTERSECT, false)
        try {
            canvas.drawPaint(Paint().apply { color = tema.fondo })
            val s = 0.5f * min(ancho, alto) / SEMIANCHO
            val cx = ancho / 2
            val cy = alto / 2
            val ejes = superficie?.ejes ?: curva?.ejes
            val trazoEjes = Paint().apply { isAntiAlias = true; color = tema.ejes; strokeWidth = 0.8f * densidad; mode = PaintMode.STROKE }
            if (ejes != null) canvas.drawLines(aPixeles(ejes, s, cx, cy), trazoEjes)
            if (superficie != null) dibujarSuperficie(canvas, superficie, s, cx, cy)
            if (curva != null) {
                val px = aPixeles(curva.segmentos, s, cx, cy)
                val p = Paint().apply { isAntiAlias = true; strokeWidth = 2f * densidad; strokeCap = PaintStrokeCap.ROUND; mode = PaintMode.STROKE }
                for (k in curva.colores.indices) {
                    p.color = curva.colores[k]
                    canvas.drawLine(px[4 * k], px[4 * k + 1], px[4 * k + 2], px[4 * k + 3], p)
                }
            }
            val etiquetas: List<Etiqueta3D> = superficie?.etiquetas ?: curva?.etiquetas.orEmpty()
            val fuente = Font(letra, 11f * densidad)
            val texto = Paint().apply { isAntiAlias = true; color = tema.texto }
            for (e in etiquetas) {
                val t = e.texto ?: e.valor?.let(formato) ?: continue
                canvas.drawString(t, cx + s * e.x - fuente.measureTextWidth(t) / 2f, cy - s * e.y + fuente.size / 3, fuente, texto)
            }
        } finally {
            canvas.restore()
        }
    }

    private fun aPixeles(v: FloatArray, s: Float, cx: Float, cy: Float): FloatArray = FloatArray(v.size) { i -> if (i % 2 == 0) cx + s * v[i] else cy - s * v[i] }

    private fun dibujarSuperficie(canvas: Canvas, f: Fotograma3D, s: Float, cx: Float, cy: Float) {
        val n = f.vertices.size
        if (n == 0) return
        val v = FloatArray(n) { i -> if (i % 2 == 0) cx + s * f.vertices[i] else cy - s * f.vertices[i] }
        val colores = f.colores.copyOf(n / 2)
        canvas.drawVertices(VertexMode.TRIANGLES, v, colores, null, null, BlendMode.DST, Paint().apply { isAntiAlias = true })
    }
}

/** El fotograma de cualquier objeto 3D, su PNG (con el renderizador 3D) y su escena vectorial para el informe PDF. */
object ExportarPng3D {
    const val LADO = 1600

    fun fotogramas(valor: Any, cam: Camara): Pair<Fotograma3D?, FotogramaCurva3D?> = when (valor) {
        is Superficie3D -> valor.fotograma(cam) to null
        is Malla3D -> valor.fotograma(cam) to null
        is Curva3D -> null to valor.fotograma(cam)
        is Flechas3D -> null to valor.fotograma(cam)
        else -> null to null
    }

    private val formato = { v: Double -> FormulaLegible.corto(v).replace('.', ',').replace('-', '−') }

    fun bytes(valor: Any, cam: Camara, lado: Int = LADO): ByteArray {
        val (sup, cur) = fotogramas(valor, cam)
        val superficie = Surface.makeRasterN32Premul(lado, lado)
        RenderizadorTresD.dibujar(superficie.canvas, sup, cur, lado.toFloat(), lado.toFloat(), 2f, TemaGrafico.Claro, formato)
        return superficie.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
    }

    fun escena(valor: Any, cam: Camara): PlotScene? {
        val (sup, cur) = fotogramas(valor, cam)
        if (sup == null && cur == null) return null
        return Superficies3D.comoEscena(sup, cur, formato)
    }
}
