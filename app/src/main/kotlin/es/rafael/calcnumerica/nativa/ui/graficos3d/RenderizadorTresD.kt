package es.rafael.calcnumerica.nativa.ui.graficos3d

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.Build
import es.rafael.calcnumerica.core.plot.Etiqueta3D
import es.rafael.calcnumerica.core.plot.Fotograma3D
import es.rafael.calcnumerica.core.plot.FotogramaCurva3D
import es.rafael.calcnumerica.nativa.ui.graficos.TemaGrafico
import kotlin.math.min

/**
 * Dibuja un fotograma 3D (una superficie o una curva, ya proyectadas y ordenadas en `:core`) sobre un `android.graphics.Canvas`: la pantalla,
 * un `Bitmap` o un PDF. Las coordenadas normalizadas se escalan para que la caja girada quepa en el recuadro. Los triángulos sombreados van
 * en el orden del pintor con `drawVertices` (colores por vértice); en un lienzo acelerado por hardware de Android < 10, que no admite esos
 * colores, cada celda se dibuja con un `Path`.
 */
object RenderizadorTresD {
    /** La caja [−1, 1]³ girada mide como mucho 2√3 ≈ 3,46 de ancho: con este margen cabe a zoom 1 y perspectiva moderada. */
    private const val SEMIANCHO = 1.95f

    private var buffer = FloatArray(0)
    private var coloresBuffer = IntArray(0)

    fun dibujar(
        canvas: Canvas, superficie: Fotograma3D?, curva: FotogramaCurva3D?, ancho: Float, alto: Float, densidad: Float, tema: TemaGrafico,
        formato: (Double) -> String,
    ) {
        canvas.save()
        canvas.clipRect(0f, 0f, ancho, alto)
        try {
            canvas.drawColor(tema.fondo)
            val s = 0.5f * min(ancho, alto) / SEMIANCHO
            val cx = ancho / 2
            val cy = alto / 2
            val ejes = superficie?.ejes ?: curva?.ejes
            val trazoEjes = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tema.ejes; strokeWidth = 0.8f * densidad; style = Paint.Style.STROKE }
            if (ejes != null) canvas.drawLines(aPixeles(ejes, s, cx, cy), trazoEjes)
            if (superficie != null) dibujarSuperficie(canvas, superficie, s, cx, cy)
            if (curva != null) {
                val px = aPixeles(curva.segmentos, s, cx, cy)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 2f * densidad; strokeCap = Paint.Cap.ROUND }
                for (k in curva.colores.indices) {
                    p.color = curva.colores[k]
                    canvas.drawLine(px[4 * k], px[4 * k + 1], px[4 * k + 2], px[4 * k + 3], p)
                }
            }
            val etiquetas: List<Etiqueta3D> = superficie?.etiquetas ?: curva?.etiquetas.orEmpty()
            val texto = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tema.texto; textSize = 11f * densidad; textAlign = Paint.Align.CENTER }
            for (e in etiquetas) {
                val t = e.texto ?: e.valor?.let(formato) ?: continue
                canvas.drawText(t, cx + s * e.x, cy - s * e.y + texto.textSize / 3, texto)
            }
        } finally {
            canvas.restore()
        }
    }

    private fun aPixeles(v: FloatArray, s: Float, cx: Float, cy: Float): FloatArray = FloatArray(v.size) { i -> if (i % 2 == 0) cx + s * v[i] else cy - s * v[i] }

    private fun dibujarSuperficie(canvas: Canvas, f: Fotograma3D, s: Float, cx: Float, cy: Float) {
        val n = f.vertices.size
        if (n == 0) return
        if (buffer.size < n) buffer = FloatArray(n)
        val v = buffer
        for (i in 0 until n) v[i] = if (i % 2 == 0) cx + s * f.vertices[i] else cy - s * f.vertices[i]
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (Build.VERSION.SDK_INT >= 29 || !canvas.isHardwareAccelerated) {
            // Android 7-9 exige (en la parte nativa) un array de colores tan largo como el de coordenadas aunque solo use la mitad:
            // con el justo, la app aborta (SIGABRT en nativeDrawVertices). Se rellena hasta n.
            if (coloresBuffer.size < n) coloresBuffer = IntArray(n)
            System.arraycopy(f.colores, 0, coloresBuffer, 0, f.colores.size)
            canvas.drawVertices(Canvas.VertexMode.TRIANGLES, n, v, 0, null, 0, coloresBuffer, 0, null, 0, 0, paint)
        } else {
            paint.style = Paint.Style.FILL
            val path = Path()
            for (c in 0 until n / 12) {
                val b = c * 12
                path.rewind()
                path.moveTo(v[b], v[b + 1]); path.lineTo(v[b + 2], v[b + 3]); path.lineTo(v[b + 4], v[b + 5]); path.lineTo(v[b + 10], v[b + 11]); path.close()
                paint.color = f.colores[c * 6]
                canvas.drawPath(path, paint)
            }
        }
    }
}
