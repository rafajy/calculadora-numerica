package es.rafael.calcnumerica.nativa.ui.graficos

import androidx.compose.ui.graphics.toArgb
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import es.rafael.calcnumerica.core.plot.Alineacion
import es.rafael.calcnumerica.core.plot.Ejes
import es.rafael.calcnumerica.core.plot.LineaHorizontal
import es.rafael.calcnumerica.core.plot.LineaVertical
import es.rafael.calcnumerica.core.plot.Marca
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Rejilla
import es.rafael.calcnumerica.core.plot.Triangulos
import es.rafael.calcnumerica.core.plot.Relleno
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.plot.Texto
import es.rafael.calcnumerica.core.plot.TipoEscala
import kotlin.math.max

/** Colores del fondo, los ejes, la rejilla y los textos de un gráfico (el tema de la app, o blanco y negro para un PDF). */
class TemaGrafico(val fondo: Int, val ejes: Int, val rejilla: Int, val texto: Int) {
    private val ajustados = HashMap<Int, Int>()

    /** Fase 29E: el color de una curva, un punto o un texto con contraste suficiente (3:1) sobre [fondo] (los oscuros se aclaran en el tema oscuro). */
    fun serie(color: Int): Int = ajustados.getOrPut(color) { es.rafael.calcnumerica.nativa.ui.theme.Contraste.ajustar(color, fondo) }

    companion object {
        val Claro = TemaGrafico(0xFFFFFFFF.toInt(), 0xFF424242.toInt(), 0xFFE0E0E0.toInt(), 0xFF212121.toInt())
        val Oscuro = TemaGrafico(0xFF1C1B1F.toInt(), 0xFFBDBDBD.toInt(), 0xFF3A3A40.toInt(), 0xFFE6E1E5.toInt())
    }
}

/**
 * El ÚNICO renderizador de [PlotScene]: dibuja sobre un `android.graphics.Canvas`, así que sirve igual para la pantalla (con `drawIntoCanvas`), para
 * un PNG (con un `Bitmap`) y para un PDF (`PdfDocument`). Calcula sus propios márgenes según el tamaño de las etiquetas; [densidad] son los píxeles
 * por dp (y por sp) para que el texto y los trazos tengan el mismo tamaño físico en cualquier salida.
 */
object RenderizadorEscena {
    fun dibujar(canvas: Canvas, escena: PlotScene, ancho: Float, alto: Float, densidad: Float, tema: TemaGrafico) {
        // El lienzo de Compose (drawIntoCanvas) NO recorta a la vista: sin este recorte el fondo tapaba la pantalla entera.
        canvas.withClip(0f, 0f, ancho, alto) { dibujarDentro(canvas, escena, ancho, alto, densidad, tema) }
    }

    private fun dibujarDentro(canvas: Canvas, escena: PlotScene, ancho: Float, alto: Float, densidad: Float, tema: TemaGrafico) {
        canvas.drawColor(tema.fondo)
        val tamanoTexto = 11f * densidad
        val texto = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tema.texto; textSize = tamanoTexto }
        val vista = escena.vista()
        val disposicion = disponer(escena, ancho, alto, densidad, texto) ?: return
        val area = disposicion.area
        val marcasX = disposicion.marcasX
        val marcasY = disposicion.marcasY
        val arriba = disposicion.arriba

        fun px(x: Double): Float? = Ejes.fraccion(x, vista.xMin, vista.xMax, escena.ejeX.escala)?.let { area.left + (it * area.width()).toFloat().coerceIn(-1e6f, 1e6f) }
        fun py(y: Double): Float? = Ejes.fraccion(y, vista.yMin, vista.yMax, escena.ejeY.escala)?.let { area.bottom - (it * area.height()).toFloat().coerceIn(-1e6f, 1e6f) }

        // rejilla y marcas
        val rejilla = Paint().apply { color = tema.rejilla; strokeWidth = 1f * densidad }
        val ejes = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tema.ejes; strokeWidth = 1.2f * densidad; style = Paint.Style.STROKE }
        for (m in marcasX) px(m.valor)?.takeIf { it in area.left..area.right }?.let { x ->
            canvas.drawLine(x, area.top, x, area.bottom, rejilla.apply { alpha = if (m.principal) 255 else 110 })
        }
        for (m in marcasY) py(m.valor)?.takeIf { it in area.top..area.bottom }?.let { y ->
            canvas.drawLine(area.left, y, area.right, y, rejilla.apply { alpha = if (m.principal) 255 else 110 })
        }
        canvas.drawRect(area, ejes)

        // contenido recortado al área
        canvas.withClip(area) {
            for (p in escena.primitivas) {
                when (p) {
                    is Polilinea -> dibujarPolilinea(canvas, p, ::px, ::py, densidad, tema)
                    is Rejilla -> {
                        val relleno = Paint().apply { style = Paint.Style.FILL }
                        val dx = (p.xMax - p.xMin) / p.columnas
                        val dy = (p.yMax - p.yMin) / p.filas
                        for (f in 0 until p.filas) for (c in 0 until p.columnas) {
                            val x0 = px(p.xMin + c * dx) ?: continue
                            val x1 = px(p.xMin + (c + 1) * dx) ?: continue
                            val y0 = py(p.yMin + f * dy) ?: continue
                            val y1 = py(p.yMin + (f + 1) * dy) ?: continue
                            relleno.color = p.colores[f * p.columnas + c]
                            // medio píxel de solape para que no se vean costuras entre celdas
                            canvas.drawRect(minOf(x0, x1) - 0.5f, minOf(y0, y1) - 0.5f, maxOf(x0, x1) + 0.5f, maxOf(y0, y1) + 0.5f, relleno)
                        }
                    }
                    is Triangulos -> {
                        // fase 23G: cada triángulo como un camino (relleno con su color y, si hay borde, sus lados)
                        val relleno = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
                        val lados = p.borde?.let { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = it; style = Paint.Style.STROKE; strokeWidth = p.grosorBorde * densidad } }
                        val camino = android.graphics.Path()
                        for (t in 0 until p.indices.size / 3) {
                            val a = p.indices[3 * t]; val b = p.indices[3 * t + 1]; val c = p.indices[3 * t + 2]
                            val ax = px(p.xs[a]) ?: continue; val ay = py(p.ys[a]) ?: continue
                            val bx = px(p.xs[b]) ?: continue; val by = py(p.ys[b]) ?: continue
                            val cx = px(p.xs[c]) ?: continue; val cy = py(p.ys[c]) ?: continue
                            camino.reset(); camino.moveTo(ax, ay); camino.lineTo(bx, by); camino.lineTo(cx, cy); camino.close()
                            p.colores?.let { relleno.color = it[t]; canvas.drawPath(camino, relleno) }
                            lados?.let { canvas.drawPath(camino, it) }
                        }
                    }
                    is Relleno -> {
                        // un polígono por tramos: un punto no finito lo corta (la región entre curvas con huecos)
                        val pintura = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.color; style = Paint.Style.FILL }
                        val camino = android.graphics.Path()
                        var vacio = true
                        for (i in p.xs.indices) {
                            val x = px(p.xs[i])
                            val y = py(p.ys[i])
                            if (x == null || y == null) {
                                if (!vacio) { camino.close(); canvas.drawPath(camino, pintura); camino.reset(); vacio = true }
                                continue
                            }
                            if (vacio) { camino.moveTo(x, y); vacio = false } else camino.lineTo(x, y)
                        }
                        if (!vacio) { camino.close(); canvas.drawPath(camino, pintura) }
                    }
                    is Puntos -> {
                        // Auditoría 2026-12-02 (BUG-012): toda la nube en UNA llamada a drawPoints; con el extremo redondo y el grosor igual al
                        // diámetro, cada punto es el mismo círculo que antes. Con un drawCircle por punto, los 40 000 del diagrama de bifurcación
                        // bloqueaban el hilo principal varios segundos por fotograma en Android 7.
                        val pintura = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = tema.serie(p.color); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = 2 * p.radio * densidad
                        }
                        val coordenadas = FloatArray(2 * p.xs.size)
                        var n = 0
                        for (i in p.xs.indices) {
                            val x = px(p.xs[i]) ?: continue
                            val y = py(p.ys[i]) ?: continue
                            coordenadas[n++] = x
                            coordenadas[n++] = y
                        }
                        if (n > 0) canvas.drawPoints(coordenadas, 0, n, pintura)
                    }
                    is LineaVertical -> px(p.x)?.let { x -> canvas.drawLine(x, area.top, x, area.bottom, trazo(tema.serie(p.color), p.grosor * densidad, p.discontinua, densidad)) }
                    is LineaHorizontal -> py(p.y)?.let { y -> canvas.drawLine(area.left, y, area.right, y, trazo(tema.serie(p.color), p.grosor * densidad, p.discontinua, densidad)) }
                    is Texto -> {
                        val x = px(p.x) ?: continue
                        val y = py(p.y) ?: continue
                        val t = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = tema.serie(p.color)
                            textSize = p.tamano * densidad
                            textAlign = when (p.alineacion) { Alineacion.IZQUIERDA -> Paint.Align.LEFT; Alineacion.CENTRO -> Paint.Align.CENTER; Alineacion.DERECHA -> Paint.Align.RIGHT }
                        }
                        canvas.drawText(p.texto, x, y, t)
                    }
                }
            }
        }

        // etiquetas de los ejes, fuera del área
        texto.textAlign = Paint.Align.RIGHT
        for (m in marcasY.filter { it.principal }) py(m.valor)?.takeIf { it in area.top..area.bottom }?.let { y -> canvas.drawText(m.etiqueta, area.left - 5f * densidad, y + tamanoTexto * 0.35f, texto) }
        texto.textAlign = Paint.Align.CENTER
        var ultimoFinX = Float.NEGATIVE_INFINITY
        for (m in marcasX.filter { it.principal }) px(m.valor)?.takeIf { it in area.left..area.right }?.let { x ->
            val mitad = texto.measureText(m.etiqueta) / 2f
            if (x - mitad > ultimoFinX + 4f * densidad) { // no se pisan las etiquetas
                canvas.drawText(m.etiqueta, x, area.bottom + tamanoTexto * 1.3f, texto)
                ultimoFinX = x + mitad
            }
        }
        if (escena.ejeX.etiqueta.isNotEmpty()) canvas.drawText(escena.ejeX.etiqueta, (area.left + area.right) / 2f, alto - 6f * densidad, texto)
        texto.textAlign = Paint.Align.LEFT
        escena.titulo?.let { canvas.drawText(it + if (escena.ejeY.etiqueta.isNotEmpty() && escena.ejeY.etiqueta != it) "  ·  ${escena.ejeY.etiqueta}" else "", area.left, arriba - 6f * densidad, texto) }
    }

    /** Dónde cae la zona de dibujo (sin los márgenes de las etiquetas) y las marcas de cada eje. */
    class Disposicion(val area: RectF, val marcasX: List<Marca>, val marcasY: List<Marca>, val arriba: Float)

    private fun disponer(escena: PlotScene, ancho: Float, alto: Float, densidad: Float, texto: Paint): Disposicion? {
        val vista = escena.vista()
        val logX = escena.ejeX.escala == TipoEscala.LOGARITMICA
        val logY = escena.ejeY.escala == TipoEscala.LOGARITMICA
        // los márgenes salen del ancho de las etiquetas del eje y
        val altoMinimo = 120f * densidad
        val anchoMinimo = 120f * densidad
        if (ancho < anchoMinimo || alto < altoMinimo) return null
        val maxMarcasY = ((alto / (38f * densidad)).toInt()).coerceIn(2, 10)
        val maxMarcasX = ((ancho / (70f * densidad)).toInt()).coerceIn(2, 10)
        val marcasY = if (logY) Ejes.marcasLogaritmicas(vista.yMin, vista.yMax) else Ejes.marcasLineales(vista.yMin, vista.yMax, maxMarcasY)
        val marcasX = if (logX) Ejes.marcasLogaritmicas(vista.xMin, vista.xMax) else Ejes.marcasLineales(vista.xMin, vista.xMax, maxMarcasX)
        val anchoEtiquetasY = marcasY.filter { it.principal }.maxOfOrNull { texto.measureText(it.etiqueta) } ?: 0f
        val izquierda = anchoEtiquetasY + 12f * densidad
        val arriba = (if (escena.titulo != null) 22f else 8f) * densidad
        val derecha = 10f * densidad
        val abajo = (if (escena.ejeX.etiqueta.isNotEmpty()) 36f else 22f) * densidad
        val area = RectF(izquierda, arriba, ancho - derecha, alto - abajo)
        if (area.width() <= 20f || area.height() <= 20f) return null
        return Disposicion(area, marcasX, marcasY, arriba)
    }

    /**
     * La zona de dibujo (el recuadro de los ejes) que tendría [escena] en un lienzo de [ancho] × [alto] píxeles, o `null` si es demasiado pequeño.
     * Los gestos la usan para pasar de píxeles a datos con la MISMA geometría que el dibujo.
     */
    fun zonaDeDibujo(escena: PlotScene, ancho: Float, alto: Float, densidad: Float): RectF? {
        val texto = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f * densidad }
        return disponer(escena, ancho, alto, densidad, texto)?.area
    }

    private fun trazo(color: Int, grosor: Float, discontinuo: Boolean, densidad: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        strokeWidth = max(grosor, 1f)
        style = Paint.Style.STROKE
        if (discontinuo) pathEffect = DashPathEffect(floatArrayOf(6f * densidad, 4f * densidad), 0f)
    }

    /** Une los puntos válidos; un NaN (o un valor no representable en la escala) corta la línea en trozos. */
    private fun dibujarPolilinea(canvas: Canvas, p: Polilinea, px: (Double) -> Float?, py: (Double) -> Float?, densidad: Float, tema: TemaGrafico) {
        val pintura = trazo(tema.serie(p.color), p.grosor * densidad, p.discontinua, densidad)
        val camino = Path()
        var abierto = false
        for (i in p.xs.indices) {
            val x = px(p.xs[i])
            val y = py(p.ys[i])
            if (x == null || y == null) {
                abierto = false
                continue
            }
            if (!abierto) camino.moveTo(x, y) else camino.lineTo(x, y)
            abierto = true
        }
        canvas.drawPath(camino, pintura)
    }

    /** La escena como imagen (para exportar a PNG y para las pruebas). */
    fun aBitmap(escena: PlotScene, anchoPx: Int, altoPx: Int, densidad: Float, tema: TemaGrafico = TemaGrafico.Claro): Bitmap {
        val bitmap = createBitmap(anchoPx, altoPx)
        dibujar(Canvas(bitmap), escena, anchoPx.toFloat(), altoPx.toFloat(), densidad, tema)
        return bitmap
    }

    /** Las marcas que se dibujarían en cada eje (las pruebas comprueban que son las esperadas). */
    internal fun marcas(escena: PlotScene, maxMarcas: Int = 6): Pair<List<Marca>, List<Marca>> {
        val v = escena.vista()
        val x = if (escena.ejeX.escala == TipoEscala.LOGARITMICA) Ejes.marcasLogaritmicas(v.xMin, v.xMax) else Ejes.marcasLineales(v.xMin, v.xMax, maxMarcas)
        val y = if (escena.ejeY.escala == TipoEscala.LOGARITMICA) Ejes.marcasLogaritmicas(v.yMin, v.yMax) else Ejes.marcasLineales(v.yMin, v.yMax, maxMarcas)
        return x to y
    }
}

/** Fase 29E: el tema de las gráficas con los colores de la paleta elegida (fondo, ejes, rejilla y texto), claro u oscuro según el tema de la app. */
@androidx.compose.runtime.Composable
fun temaGraficoActual(): TemaGrafico {
    val c = androidx.compose.material3.MaterialTheme.colorScheme
    return androidx.compose.runtime.remember(c) {
        TemaGrafico(c.surfaceContainerLowest.toArgbSimple(), c.onSurfaceVariant.toArgbSimple(), c.outlineVariant.toArgbSimple(), c.onSurface.toArgbSimple())
    }
}

/** ¿El tema de la app es oscuro? (el elegido en Ajustes, no el del sistema). */
@androidx.compose.runtime.Composable
fun temaOscuro(): Boolean = Contrasteluminancia(androidx.compose.material3.MaterialTheme.colorScheme.surface.toArgbSimple()) < 0.5

private fun androidx.compose.ui.graphics.Color.toArgbSimple(): Int = toArgb()
private fun Contrasteluminancia(c: Int) = es.rafael.calcnumerica.nativa.ui.theme.Contraste.luminancia(c)
