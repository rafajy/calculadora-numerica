package es.rafael.calcnumerica.core.plot

import java.lang.Math
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min

/**
 * Una escena de gráfico: lista de primitivas EN COORDENADAS DE DATOS más la especificación de los ejes. La genera `:core` (lógica pura,
 * probada en JVM) y la dibuja un único renderizador de `:app` sobre `android.graphics.Canvas`, que reutilizan la pantalla, el PNG y el PDF.
 * Los colores son ARGB (`0xFF1F4E8C.toInt()`).
 */
class PlotScene(
    val primitivas: List<Primitiva>,
    val ejeX: EjeSpec = EjeSpec(),
    val ejeY: EjeSpec = EjeSpec(),
    val titulo: String? = null,
) {
    /** Límites de datos que abarcan las primitivas (con la escala de cada eje), o [Vista.VACIA] si no hay nada que dibujar. */
    fun vista(): Vista = Vista.ajustada(this)
}

enum class TipoEscala { LINEAL, LOGARITMICA }

/** Un eje: su escala y su etiqueta; [min]/[max] fijan el rango (si no, se ajusta a los datos). */
data class EjeSpec(val etiqueta: String = "", val escala: TipoEscala = TipoEscala.LINEAL, val min: Double? = null, val max: Double? = null)

sealed interface Primitiva

/** Una línea quebrada por (xs[i], ys[i]); un NaN (o un valor no positivo en un eje logarítmico) corta la línea. */
class Polilinea(val xs: DoubleArray, val ys: DoubleArray, val color: Int, val grosor: Float = 1.5f, val discontinua: Boolean = false) : Primitiva {
    init {
        require(xs.size == ys.size) { "xs e ys deben tener la misma longitud" }
    }
}

/** Puntos sueltos (los marcadores de las iteraciones, de la raíz…). */
class Puntos(val xs: DoubleArray, val ys: DoubleArray, val color: Int, val radio: Float = 3f) : Primitiva {
    init {
        require(xs.size == ys.size) { "xs e ys deben tener la misma longitud" }
    }
}

/**
 * Una rejilla de [filas] × [columnas] celdas de color que cubre [xMin, xMax] × [yMin, yMax] (mapa de calor); [colores] va por filas, la fila 0 abajo
 * (y = yMin). Se dibuja con rectángulos (vectorial también en el PDF), así que conviene no pasar de unas 120 × 120 celdas.
 */
class Rejilla(val xMin: Double, val xMax: Double, val yMin: Double, val yMax: Double, val filas: Int, val columnas: Int, val colores: IntArray) : Primitiva {
    init {
        require(filas > 0 && columnas > 0 && colores.size == filas * columnas) { "la rejilla necesita filas × columnas colores" }
    }
}

/**
 * Fase 23G: triángulos (una malla, o un campo sobre ella): [indices] tiene tres índices de ([xs], [ys]) por triángulo; cada uno se rellena con su
 * color de [colores] (si no es null) y, si [borde] no es null, se dibujan sus lados de ese color. Se pinta con caminos (vectorial también en el PDF).
 */
class Triangulos(val xs: DoubleArray, val ys: DoubleArray, val indices: IntArray, val colores: IntArray?, val borde: Int?, val grosorBorde: Float = 0.6f) : Primitiva {
    init {
        require(xs.size == ys.size && indices.size % 3 == 0) { "tres índices por triángulo" }
        require(colores == null || colores.size == indices.size / 3) { "un color por triángulo" }
    }
}

class LineaVertical(val x: Double, val color: Int, val grosor: Float = 1f, val discontinua: Boolean = true) : Primitiva
class LineaHorizontal(val y: Double, val color: Int, val grosor: Float = 1f, val discontinua: Boolean = true) : Primitiva

enum class Alineacion { IZQUIERDA, CENTRO, DERECHA }

/** Un texto anclado en (x, y) de datos. */
/** Un polígono relleno (fase 21G: la región entre curvas, los rectángulos de Riemann): [color] con su transparencia (ARGB). */
class Relleno(val xs: DoubleArray, val ys: DoubleArray, val color: Int) : Primitiva {
    init {
        require(xs.size == ys.size) { "xs e ys deben tener la misma longitud" }
    }
}

class Texto(val x: Double, val y: Double, val texto: String, val color: Int, val tamano: Float = 11f, val alineacion: Alineacion = Alineacion.IZQUIERDA) : Primitiva

/** Una marca de un eje: dónde va ([valor]) y qué se escribe. */
data class Marca(val valor: Double, val etiqueta: String, val principal: Boolean = true)

/** Rectángulo de datos visible. */
data class Vista(val xMin: Double, val xMax: Double, val yMin: Double, val yMax: Double) {
    companion object {
        val VACIA = Vista(0.0, 1.0, 0.0, 1.0)

        internal fun ajustada(escena: PlotScene): Vista {
            val x = Rango(escena.ejeX.escala == TipoEscala.LOGARITMICA)
            val y = Rango(escena.ejeY.escala == TipoEscala.LOGARITMICA)
            for (p in escena.primitivas) {
                when (p) {
                    is Polilinea -> { p.xs.forEach(x::anadir); p.ys.forEach(y::anadir) }
                    is Puntos -> { p.xs.forEach(x::anadir); p.ys.forEach(y::anadir) }
                    is Relleno -> { p.xs.forEach(x::anadir); p.ys.forEach(y::anadir) }
                    is LineaVertical -> x.anadir(p.x)
                    is LineaHorizontal -> y.anadir(p.y)
                    is Texto -> Unit // un texto no estira el rango
                    is Rejilla -> { x.anadir(p.xMin); x.anadir(p.xMax); y.anadir(p.yMin); y.anadir(p.yMax) }
                    is Triangulos -> { p.xs.forEach(x::anadir); p.ys.forEach(y::anadir) }
                }
            }
            val xs = x.resolver(escena.ejeX)
            val ys = y.resolver(escena.ejeY)
            return Vista(xs.first, xs.second, ys.first, ys.second)
        }
    }
}

/** Acumula el mínimo y el máximo de los valores válidos de un eje (finitos; positivos si es logarítmico). */
private class Rango(private val logaritmico: Boolean) {
    var minimo = Double.POSITIVE_INFINITY
    var maximo = Double.NEGATIVE_INFINITY

    fun anadir(v: Double) {
        if (!v.isFinite() || (logaritmico && v <= 0.0)) return
        minimo = min(minimo, v)
        maximo = max(maximo, v)
    }

    /** El rango final: el pedido por el eje, o el de los datos con un 5 % de margen (y nunca de anchura cero). */
    fun resolver(eje: EjeSpec): Pair<Double, Double> {
        var lo = eje.min ?: if (minimo.isFinite()) minimo else if (logaritmico) 1.0 else 0.0
        var hi = eje.max ?: if (maximo.isFinite()) maximo else if (logaritmico) 10.0 else 1.0
        if (logaritmico) {
            lo = lo.coerceAtLeast(Double.MIN_VALUE * 1e10)
            if (hi <= lo) hi = lo * 10.0
            val margen = (log10(hi) - log10(lo)) * 0.05
            if (eje.min == null) lo = Math.pow(10.0, log10(lo) - margen)
            if (eje.max == null) hi = Math.pow(10.0, log10(hi) + margen)
            if (hi / lo < 10.0 && eje.min == null && eje.max == null) { // un solo valor: una década alrededor
                val centro = lo
                lo = centro / 3.0
                hi = centro * 3.0
            }
        } else {
            if (hi <= lo) {
                val ancho = if (lo == 0.0) 1.0 else abs(lo) * 0.5
                lo -= ancho
                hi += ancho
            } else {
                val margen = (hi - lo) * 0.05
                if (eje.min == null) lo -= margen
                if (eje.max == null) hi += margen
            }
        }
        return lo to hi
    }
}
