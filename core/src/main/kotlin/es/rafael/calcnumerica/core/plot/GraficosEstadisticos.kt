package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.stats.Descriptiva
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Los números de un diagrama de caja: cuartiles de tipo 7 (los de la 17C), bigotes de Tukey y valores atípicos. */
class Caja internal constructor(val nombre: String, val minimo: Double, val q1: Double, val mediana: Double, val q3: Double, val maximo: Double, val bigoteInferior: Double, val bigoteSuperior: Double, val atipicos: DoubleArray)

/** Recta de mínimos cuadrados y = a + b·x de una nube de puntos, con el coeficiente de correlación r. */
class RectaDispersion internal constructor(val a: Double, val b: Double, val r: Double)

/**
 * **Gráficos estadísticos** (fase 27H, PH08): diagrama de caja (Tukey, *Exploratory Data Analysis*, 1977) con los cuartiles de la estadística
 * descriptiva de la 17C (tipo 7 de Hyndman y Fan) y bigotes hasta el último dato dentro de 1,5·RIC; diagrama de dispersión con la recta de
 * mínimos cuadrados (datos centrados) y su r.
 */
object GraficosEstadisticos {
    /** La caja de [datos] (al menos dos números finitos), o null. */
    fun caja(nombre: String, datos: DoubleArray): Caja? {
        if (datos.size < 2 || datos.any { !it.isFinite() }) return null
        val d = (Descriptiva.de(datos) as? Resultado.Exito)?.valor ?: return null
        val ric = d.q3 - d.q1
        val lo = d.q1 - 1.5 * ric; val hi = d.q3 + 1.5 * ric
        val dentro = datos.filter { it in lo..hi }
        return Caja(nombre, d.minimo, d.q1, d.mediana, d.q3, d.maximo, dentro.min(), dentro.max(), datos.filter { it < lo || it > hi }.sorted().toDoubleArray())
    }

    /** Las cajas en vertical, una por serie, en x = 1, 2, … */
    fun escenaCajas(cajas: List<Caja>): PlotScene {
        val prims = ArrayList<Primitiva>()
        for ((k, c) in cajas.withIndex()) {
            val x = k + 1.0; val w = 0.3
            val color = Graficos2D.color(k)
            prims.add(Relleno(doubleArrayOf(x - w, x + w, x + w, x - w), doubleArrayOf(c.q1, c.q1, c.q3, c.q3), (color and 0x00FFFFFF) or 0x40000000))
            prims.add(Polilinea(doubleArrayOf(x - w, x + w, x + w, x - w, x - w), doubleArrayOf(c.q1, c.q1, c.q3, c.q3, c.q1), color, 1.6f))
            prims.add(Polilinea(doubleArrayOf(x - w, x + w), doubleArrayOf(c.mediana, c.mediana), color, 2.6f))
            prims.add(Polilinea(doubleArrayOf(x, x, Double.NaN, x, x), doubleArrayOf(c.q3, c.bigoteSuperior, Double.NaN, c.q1, c.bigoteInferior), color, 1.4f))
            prims.add(Polilinea(doubleArrayOf(x - w / 2, x + w / 2, Double.NaN, x - w / 2, x + w / 2), doubleArrayOf(c.bigoteSuperior, c.bigoteSuperior, Double.NaN, c.bigoteInferior, c.bigoteInferior), color, 1.4f))
            if (c.atipicos.isNotEmpty()) prims.add(Puntos(DoubleArray(c.atipicos.size) { x }, c.atipicos, color, 3.5f))
            prims.add(Texto(x, min(c.bigoteInferior, c.atipicos.minOrNull() ?: c.bigoteInferior), c.nombre, color, 10f, Alineacion.CENTRO))
        }
        return PlotScene(prims, EjeSpec("", min = 0.3, max = cajas.size + 0.7), EjeSpec(""))
    }

    fun recta(x: DoubleArray, y: DoubleArray): RectaDispersion? {
        if (x.size != y.size || x.size < 2) return null
        val mx = x.average(); val my = y.average()
        var sxy = 0.0; var sxx = 0.0; var syy = 0.0
        for (i in x.indices) { val dx = x[i] - mx; val dy = y[i] - my; sxy += dx * dy; sxx += dx * dx; syy += dy * dy }
        if (!(sxx > 0)) return null
        val b = sxy / sxx
        return RectaDispersion(my - b * mx, b, if (syy > 0) sxy / sqrt(sxx * syy) else 1.0)
    }

    fun escenaDispersion(x: DoubleArray, y: DoubleArray, conRecta: Boolean): PlotScene {
        val prims = ArrayList<Primitiva>()
        prims.add(Puntos(x, y, Graficos2D.color(0), 3.5f))
        if (conRecta) recta(x, y)?.let { r ->
            val x0 = x.min(); val x1 = x.max()
            prims.add(Polilinea(doubleArrayOf(x0, x1), doubleArrayOf(r.a + r.b * x0, r.a + r.b * x1), Graficos2D.color(1), 1.8f))
        }
        val dx = max(x.max() - x.min(), 1e-300) * 0.05; val dy = max(y.max() - y.min(), 1e-300) * 0.05
        return PlotScene(prims, EjeSpec("x", min = x.min() - dx, max = x.max() + dx), EjeSpec("y", min = y.min() - dy, max = y.max() + dy))
    }
}
