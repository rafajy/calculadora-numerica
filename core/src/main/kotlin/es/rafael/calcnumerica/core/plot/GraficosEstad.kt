package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.interp.DistribucionT
import es.rafael.calcnumerica.core.stats.Binomial
import es.rafael.calcnumerica.core.stats.ChiCuadrado
import es.rafael.calcnumerica.core.stats.Histograma
import es.rafael.calcnumerica.core.stats.Normal
import es.rafael.calcnumerica.core.stats.Poisson
import es.rafael.calcnumerica.core.stats.TipoDistribucion
import kotlin.math.max
import kotlin.math.min

/** Las gráficas del módulo Estadística (fase 17C): el histograma de los datos y la densidad (o las probabilidades) de una distribución. */
object GraficosEstad {
    const val COLOR_BARRA = GraficosRaiz.COLOR_CURVA
    const val COLOR_MARCA = 0xFFC62828.toInt()
    const val COLOR_CUANTIL = 0xFF2E7D32.toInt()

    /** Cada barra es un rectángulo cerrado (el renderizador no tiene barras: se dibujan con polilíneas). */
    fun histograma(h: Histograma): PlotScene? {
        if (h.cuentas.isEmpty()) return null
        val prim = ArrayList<Primitiva>()
        for (i in h.cuentas.indices) {
            val a = h.bordes[i]
            val b = h.bordes[i + 1]
            val c = h.cuentas[i].toDouble()
            prim.add(Polilinea(doubleArrayOf(a, a, b, b, a), doubleArrayOf(0.0, c, c, 0.0, 0.0), COLOR_BARRA, 2f))
        }
        val maxC = h.cuentas.max().toDouble()
        return PlotScene(prim, EjeSpec("x", min = h.bordes.first(), max = h.bordes.last()), EjeSpec("frecuencia", min = 0.0, max = maxC * 1.1 + 0.5))
    }

    /**
     * La densidad (continuas) o las probabilidades P(X = k) como palitos (discretas) entre los cuantiles 0,001 y 0,999, con una línea en [x] (roja) y en el
     * [cuantil] (verde) si se han pedido.
     */
    fun distribucion(tipo: TipoDistribucion, a: Double, b: Double, x: Double?, cuantil: Double?): PlotScene? {
        val prim = ArrayList<Primitiva>()
        val ejeY: String
        var lo: Double
        var hi: Double
        if (tipo.discreta) {
            val (k0, k1) = when (tipo) {
                TipoDistribucion.BINOMIAL -> Binomial.cuantil(0.001, a.toInt(), b) to Binomial.cuantil(0.999, a.toInt(), b)
                else -> Poisson.cuantil(0.001, a) to Poisson.cuantil(0.999, a)
            }
            val pasos = (k1 - k0 + 1).coerceAtMost(400)
            val ks = DoubleArray(pasos) { (k0 + it).toDouble() }
            val ps = DoubleArray(pasos) { if (tipo == TipoDistribucion.BINOMIAL) Binomial.probabilidad(k0 + it, a.toInt(), b) else Poisson.probabilidad(k0 + it, a) }
            for (i in ks.indices) prim.add(Polilinea(doubleArrayOf(ks[i], ks[i]), doubleArrayOf(0.0, ps[i]), COLOR_BARRA, 3f))
            prim.add(Puntos(ks, ps, COLOR_BARRA, 3.5f))
            lo = ks.first() - 0.5
            hi = ks.last() + 0.5
            ejeY = "P(X = k)"
        } else {
            val q = { p: Double ->
                when (tipo) {
                    TipoDistribucion.NORMAL -> Normal.cuantil(p, a, b)
                    TipoDistribucion.T -> DistribucionT.cuantil(p, a)
                    else -> ChiCuadrado.cuantil(p, a)
                }
            }
            lo = if (tipo == TipoDistribucion.CHI2) 0.0 else q(0.001)
            hi = q(0.999)
            if (!(hi > lo)) return null
            val n = 400
            val xs = DoubleArray(n + 1) { lo + (hi - lo) * it / n }
            val ys = DoubleArray(xs.size) {
                when (tipo) {
                    TipoDistribucion.NORMAL -> Normal.densidad(xs[it], a, b)
                    TipoDistribucion.T -> DistribucionT.densidad(xs[it], a)
                    else -> ChiCuadrado.densidad(xs[it], a)
                }
            }
            // la χ² con k < 2 tiende a ∞ en 0: no se dibuja ese punto
            for (i in ys.indices) if (!ys[i].isFinite()) ys[i] = Double.NaN
            prim.add(Polilinea(xs, ys, COLOR_BARRA, 2f))
            ejeY = "f(x)"
        }
        x?.let { prim.add(LineaVertical(it, COLOR_MARCA, 1.5f, false)); lo = min(lo, it); hi = max(hi, it) }
        cuantil?.let { if (it.isFinite()) { prim.add(LineaVertical(it, COLOR_CUANTIL, 1.5f, true)); lo = min(lo, it); hi = max(hi, it) } }
        return PlotScene(prim, EjeSpec("x", min = lo, max = hi), EjeSpec(ejeY))
    }
}
