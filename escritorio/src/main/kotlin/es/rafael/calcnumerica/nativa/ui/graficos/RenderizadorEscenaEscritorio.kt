package es.rafael.calcnumerica.nativa.ui.graficos

import android.graphics.RectF
import androidx.compose.ui.graphics.toArgb
import es.rafael.calcnumerica.core.plot.Alineacion
import es.rafael.calcnumerica.core.plot.Ejes
import es.rafael.calcnumerica.core.plot.LineaHorizontal
import es.rafael.calcnumerica.core.plot.LineaVertical
import es.rafael.calcnumerica.core.plot.Marca
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.plot.Rejilla
import es.rafael.calcnumerica.core.plot.Relleno
import es.rafael.calcnumerica.core.plot.Texto
import es.rafael.calcnumerica.core.plot.TipoEscala
import es.rafael.calcnumerica.core.plot.Triangulos
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.PathEffect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.jetbrains.skia.Typeface
import kotlin.math.max

/** Colores del fondo, los ejes, la rejilla y los textos de un gráfico (el tema de la app, o blanco y negro para un PDF). */
class TemaGrafico(val fondo: Int, val ejes: Int, val rejilla: Int, val texto: Int) {
    private val ajustados = HashMap<Int, Int>()

    /** El color de una curva, un punto o un texto con contraste suficiente (3:1) sobre [fondo]. */
    fun serie(color: Int): Int = ajustados.getOrPut(color) { es.rafael.calcnumerica.nativa.ui.theme.Contraste.ajustar(color, fondo) }

    companion object {
        val Claro = TemaGrafico(0xFFFFFFFF.toInt(), 0xFF424242.toInt(), 0xFFE0E0E0.toInt(), 0xFF212121.toInt())
        val Oscuro = TemaGrafico(0xFF1C1B1F.toInt(), 0xFFBDBDBD.toInt(), 0xFF3A3A40.toInt(), 0xFFE6E1E5.toInt())
    }
}

/**
 * La letra de las gráficas: Inter, la de la app (va en los recursos), igual en todos los sistemas y con los signos de las etiquetas (el menos
 * «−», los subíndices). Si no se pudiera leer, la sans-serif del sistema.
 */
object LetraGrafica {
    val tipo: Typeface by lazy {
        runCatching {
            val bytes = LetraGrafica::class.java.getResourceAsStream("/recursos/font/inter_regular.otf")!!.use { it.readBytes() }
            FontMgr.default.makeFromData(org.jetbrains.skia.Data.makeFromBytes(bytes))
        }.getOrNull() ?: FontMgr.default.matchFamilyStyle("sans-serif", FontStyle.NORMAL) ?: FontMgr.default.legacyMakeTypeface("", FontStyle.NORMAL)!!
    }

    fun de(tamano: Float) = Font(tipo, tamano)
}

/** Un texto con su tamaño y su alineación, como el `Paint` de texto de Android. */
internal class Letra(var color: Int, tamano: Float) {
    var fuente = LetraGrafica.de(tamano)
    val tamano: Float get() = fuente.size
    var alineacion = Alineacion.IZQUIERDA
    private val pintura = Paint().apply { isAntiAlias = true }

    fun medir(texto: String): Float = fuente.measureTextWidth(texto)

    fun dibujar(canvas: Canvas, texto: String, x: Float, y: Float) {
        val dx = when (alineacion) {
            Alineacion.IZQUIERDA -> 0f
            Alineacion.CENTRO -> medir(texto) / 2f
            Alineacion.DERECHA -> medir(texto)
        }
        pintura.color = color
        canvas.drawString(texto, x - dx, y, fuente, pintura)
    }
}

private inline fun Canvas.recortado(r: Rect, bloque: () -> Unit) {
    save()
    clipRect(r, ClipMode.INTERSECT, false)
    try {
        bloque()
    } finally {
        restore()
    }
}

private fun RectF.skia() = Rect.makeLTRB(left, top, right, bottom)

/**
 * El ÚNICO renderizador de [PlotScene] en ordenador: la traducción a Skia del de Android (misma geometría, márgenes y colores). Sirve para la
 * pantalla (`drawIntoCanvas { it.nativeCanvas }`, que en escritorio es un lienzo de Skia) y para un PNG.
 */
object RenderizadorEscena {
    fun dibujar(canvas: Canvas, escena: PlotScene, ancho: Float, alto: Float, densidad: Float, tema: TemaGrafico) {
        canvas.recortado(Rect.makeLTRB(0f, 0f, ancho, alto)) { dibujarDentro(canvas, escena, ancho, alto, densidad, tema) }
    }

    private fun relleno(color: Int, suave: Boolean = true) = Paint().apply { isAntiAlias = suave; this.color = color; mode = PaintMode.FILL }

    private fun dibujarDentro(canvas: Canvas, escena: PlotScene, ancho: Float, alto: Float, densidad: Float, tema: TemaGrafico) {
        canvas.drawPaint(relleno(tema.fondo))
        val tamanoTexto = 11f * densidad
        val texto = Letra(tema.texto, tamanoTexto)
        val vista = escena.vista()
        val disposicion = disponer(escena, ancho, alto, densidad, texto) ?: return
        val area = disposicion.area
        val marcasX = disposicion.marcasX
        val marcasY = disposicion.marcasY
        val arriba = disposicion.arriba

        fun px(x: Double): Float? = Ejes.fraccion(x, vista.xMin, vista.xMax, escena.ejeX.escala)?.let { area.left + (it * area.width()).toFloat().coerceIn(-1e6f, 1e6f) }
        fun py(y: Double): Float? = Ejes.fraccion(y, vista.yMin, vista.yMax, escena.ejeY.escala)?.let { area.bottom - (it * area.height()).toFloat().coerceIn(-1e6f, 1e6f) }

        // rejilla y marcas
        val rejilla = Paint().apply { color = tema.rejilla; strokeWidth = 1f * densidad; mode = PaintMode.STROKE }
        val ejes = Paint().apply { isAntiAlias = true; color = tema.ejes; strokeWidth = 1.2f * densidad; mode = PaintMode.STROKE }
        for (m in marcasX) px(m.valor)?.takeIf { it in area.left..area.right }?.let { x ->
            canvas.drawLine(x, area.top, x, area.bottom, rejilla.apply { alpha = if (m.principal) 255 else 110 })
        }
        for (m in marcasY) py(m.valor)?.takeIf { it in area.top..area.bottom }?.let { y ->
            canvas.drawLine(area.left, y, area.right, y, rejilla.apply { alpha = if (m.principal) 255 else 110 })
        }
        canvas.drawRect(area.skia(), ejes)

        // contenido recortado al área
        canvas.recortado(area.skia()) {
            for (p in escena.primitivas) {
                when (p) {
                    is Polilinea -> dibujarPolilinea(canvas, p, ::px, ::py, densidad, tema)
                    is Rejilla -> {
                        val r = relleno(0, suave = false)
                        val dx = (p.xMax - p.xMin) / p.columnas
                        val dy = (p.yMax - p.yMin) / p.filas
                        for (f in 0 until p.filas) for (c in 0 until p.columnas) {
                            val x0 = px(p.xMin + c * dx) ?: continue
                            val x1 = px(p.xMin + (c + 1) * dx) ?: continue
                            val y0 = py(p.yMin + f * dy) ?: continue
                            val y1 = py(p.yMin + (f + 1) * dy) ?: continue
                            r.color = p.colores[f * p.columnas + c]
                            // medio píxel de solape para que no se vean costuras entre celdas
                            canvas.drawRect(Rect.makeLTRB(minOf(x0, x1) - 0.5f, minOf(y0, y1) - 0.5f, maxOf(x0, x1) + 0.5f, maxOf(y0, y1) + 0.5f), r)
                        }
                    }
                    is Triangulos -> {
                        val r = relleno(0)
                        val lados = p.borde?.let { Paint().apply { isAntiAlias = true; color = it; mode = PaintMode.STROKE; strokeWidth = p.grosorBorde * densidad } }
                        for (t in 0 until p.indices.size / 3) {
                            val a = p.indices[3 * t]; val b = p.indices[3 * t + 1]; val c = p.indices[3 * t + 2]
                            val ax = px(p.xs[a]) ?: continue; val ay = py(p.ys[a]) ?: continue
                            val bx = px(p.xs[b]) ?: continue; val by = py(p.ys[b]) ?: continue
                            val cx = px(p.xs[c]) ?: continue; val cy = py(p.ys[c]) ?: continue
                            val camino = PathBuilder().moveTo(ax, ay).lineTo(bx, by).lineTo(cx, cy).closePath().detach()
                            p.colores?.let { r.color = it[t]; canvas.drawPath(camino, r) }
                            lados?.let { canvas.drawPath(camino, it) }
                        }
                    }
                    is Relleno -> {
                        // un polígono por tramos: un punto no finito lo corta (la región entre curvas con huecos)
                        val pintura = relleno(p.color)
                        val camino = PathBuilder()
                        var vacio = true
                        for (i in p.xs.indices) {
                            val x = px(p.xs[i])
                            val y = py(p.ys[i])
                            if (x == null || y == null) {
                                if (!vacio) { camino.closePath(); canvas.drawPath(camino.detach(), pintura); vacio = true }
                                continue
                            }
                            if (vacio) { camino.moveTo(x, y); vacio = false } else camino.lineTo(x, y)
                        }
                        if (!vacio) { camino.closePath(); canvas.drawPath(camino.detach(), pintura) }
                    }
                    is Puntos -> {
                        // toda la nube en una llamada: con el extremo redondo y el grosor igual al diámetro, cada punto es un círculo
                        val pintura = Paint().apply {
                            isAntiAlias = true; color = tema.serie(p.color); mode = PaintMode.STROKE; strokeCap = PaintStrokeCap.ROUND; strokeWidth = 2 * p.radio * densidad
                        }
                        val coordenadas = FloatArray(2 * p.xs.size)
                        var n = 0
                        for (i in p.xs.indices) {
                            val x = px(p.xs[i]) ?: continue
                            val y = py(p.ys[i]) ?: continue
                            coordenadas[n++] = x
                            coordenadas[n++] = y
                        }
                        if (n > 0) canvas.drawPoints(coordenadas.copyOf(n), pintura)
                    }
                    is LineaVertical -> px(p.x)?.let { x -> canvas.drawLine(x, area.top, x, area.bottom, trazo(tema.serie(p.color), p.grosor * densidad, p.discontinua, densidad)) }
                    is LineaHorizontal -> py(p.y)?.let { y -> canvas.drawLine(area.left, y, area.right, y, trazo(tema.serie(p.color), p.grosor * densidad, p.discontinua, densidad)) }
                    is Texto -> {
                        val x = px(p.x) ?: continue
                        val y = py(p.y) ?: continue
                        Letra(tema.serie(p.color), p.tamano * densidad).apply { alineacion = p.alineacion }.dibujar(canvas, p.texto, x, y)
                    }
                }
            }
        }

        // etiquetas de los ejes, fuera del área
        texto.alineacion = Alineacion.DERECHA
        for (m in marcasY.filter { it.principal }) py(m.valor)?.takeIf { it in area.top..area.bottom }?.let { y -> texto.dibujar(canvas, m.etiqueta, area.left - 5f * densidad, y + tamanoTexto * 0.35f) }
        texto.alineacion = Alineacion.CENTRO
        var ultimoFinX = Float.NEGATIVE_INFINITY
        for (m in marcasX.filter { it.principal }) px(m.valor)?.takeIf { it in area.left..area.right }?.let { x ->
            val mitad = texto.medir(m.etiqueta) / 2f
            if (x - mitad > ultimoFinX + 4f * densidad) { // no se pisan las etiquetas
                texto.dibujar(canvas, m.etiqueta, x, area.bottom + tamanoTexto * 1.3f)
                ultimoFinX = x + mitad
            }
        }
        if (escena.ejeX.etiqueta.isNotEmpty()) texto.dibujar(canvas, escena.ejeX.etiqueta, (area.left + area.right) / 2f, alto - 6f * densidad)
        texto.alineacion = Alineacion.IZQUIERDA
        escena.titulo?.let { texto.dibujar(canvas, it + if (escena.ejeY.etiqueta.isNotEmpty() && escena.ejeY.etiqueta != it) "  ·  ${escena.ejeY.etiqueta}" else "", area.left, arriba - 6f * densidad) }
    }

    /** Dónde cae la zona de dibujo (sin los márgenes de las etiquetas) y las marcas de cada eje. */
    class Disposicion(val area: RectF, val marcasX: List<Marca>, val marcasY: List<Marca>, val arriba: Float)

    private fun disponer(escena: PlotScene, ancho: Float, alto: Float, densidad: Float, texto: Letra): Disposicion? {
        val vista = escena.vista()
        val logX = escena.ejeX.escala == TipoEscala.LOGARITMICA
        val logY = escena.ejeY.escala == TipoEscala.LOGARITMICA
        val altoMinimo = 120f * densidad
        val anchoMinimo = 120f * densidad
        if (ancho < anchoMinimo || alto < altoMinimo) return null
        val maxMarcasY = ((alto / (38f * densidad)).toInt()).coerceIn(2, 10)
        val maxMarcasX = ((ancho / (70f * densidad)).toInt()).coerceIn(2, 10)
        val marcasY = if (logY) Ejes.marcasLogaritmicas(vista.yMin, vista.yMax) else Ejes.marcasLineales(vista.yMin, vista.yMax, maxMarcasY)
        val marcasX = if (logX) Ejes.marcasLogaritmicas(vista.xMin, vista.xMax) else Ejes.marcasLineales(vista.xMin, vista.xMax, maxMarcasX)
        val anchoEtiquetasY = marcasY.filter { it.principal }.maxOfOrNull { texto.medir(it.etiqueta) } ?: 0f
        val izquierda = anchoEtiquetasY + 12f * densidad
        val arriba = (if (escena.titulo != null) 22f else 8f) * densidad
        val derecha = 10f * densidad
        val abajo = (if (escena.ejeX.etiqueta.isNotEmpty()) 36f else 22f) * densidad
        val area = RectF(izquierda, arriba, ancho - derecha, alto - abajo)
        if (area.width() <= 20f || area.height() <= 20f) return null
        return Disposicion(area, marcasX, marcasY, arriba)
    }

    /** La zona de dibujo que tendría [escena] en un lienzo de [ancho] × [alto] píxeles, o `null` si es demasiado pequeño. */
    fun zonaDeDibujo(escena: PlotScene, ancho: Float, alto: Float, densidad: Float): RectF? =
        disponer(escena, ancho, alto, densidad, Letra(0, 11f * densidad))?.area

    private fun trazo(color: Int, grosor: Float, discontinuo: Boolean, densidad: Float) = Paint().apply {
        isAntiAlias = true
        this.color = color
        strokeWidth = max(grosor, 1f)
        mode = PaintMode.STROKE
        if (discontinuo) pathEffect = PathEffect.makeDash(floatArrayOf(6f * densidad, 4f * densidad), 0f)
    }

    /** Une los puntos válidos; un NaN (o un valor no representable en la escala) corta la línea en trozos. */
    private fun dibujarPolilinea(canvas: Canvas, p: Polilinea, px: (Double) -> Float?, py: (Double) -> Float?, densidad: Float, tema: TemaGrafico) {
        val pintura = trazo(tema.serie(p.color), p.grosor * densidad, p.discontinua, densidad)
        val camino = PathBuilder()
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
        canvas.drawPath(camino.detach(), pintura)
    }

    /** La escena como PNG de [anchoPx] × [altoPx]. */
    fun png(escena: PlotScene, anchoPx: Int, altoPx: Int, densidad: Float, tema: TemaGrafico = TemaGrafico.Claro): ByteArray {
        val superficie = Surface.makeRasterN32Premul(anchoPx, altoPx)
        dibujar(superficie.canvas, escena, anchoPx.toFloat(), altoPx.toFloat(), densidad, tema)
        return superficie.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
    }

    /** Las marcas que se dibujarían en cada eje. */
    internal fun marcas(escena: PlotScene, maxMarcas: Int = 6): Pair<List<Marca>, List<Marca>> {
        val v = escena.vista()
        val x = if (escena.ejeX.escala == TipoEscala.LOGARITMICA) Ejes.marcasLogaritmicas(v.xMin, v.xMax) else Ejes.marcasLineales(v.xMin, v.xMax, maxMarcas)
        val y = if (escena.ejeY.escala == TipoEscala.LOGARITMICA) Ejes.marcasLogaritmicas(v.yMin, v.yMax) else Ejes.marcasLineales(v.yMin, v.yMax, maxMarcas)
        return x to y
    }
}

/** El gráfico como PNG (SPEC §8), con el tema claro (fondo blanco, para documentos e impresión). */
object ExportarPng {
    const val ANCHO_PREDETERMINADO = 1600
    const val ALTO_PREDETERMINADO = 1000
    const val DENSIDAD_PREDETERMINADA = 2f

    fun bytes(escena: PlotScene, ancho: Int = ANCHO_PREDETERMINADO, alto: Int = ALTO_PREDETERMINADO, densidad: Float = DENSIDAD_PREDETERMINADA): ByteArray {
        require(ancho in 200..8000 && alto in 200..8000) { "el tamaño debe estar entre 200 y 8000 píxeles" }
        return RenderizadorEscena.png(escena, ancho, alto, densidad, TemaGrafico.Claro)
    }
}

/** El tema de las gráficas con los colores de la paleta elegida, claro u oscuro según el tema de la app. */
@androidx.compose.runtime.Composable
fun temaGraficoActual(): TemaGrafico {
    val c = androidx.compose.material3.MaterialTheme.colorScheme
    return androidx.compose.runtime.remember(c) {
        TemaGrafico(c.surfaceContainerLowest.toArgb(), c.onSurfaceVariant.toArgb(), c.outlineVariant.toArgb(), c.onSurface.toArgb())
    }
}

/** ¿El tema de la app es oscuro? (el elegido en Ajustes, no el del sistema). */
@androidx.compose.runtime.Composable
fun temaOscuro(): Boolean = es.rafael.calcnumerica.nativa.ui.theme.Contraste.luminancia(androidx.compose.material3.MaterialTheme.colorScheme.surface.toArgb()) < 0.5
