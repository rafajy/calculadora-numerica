package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.stats.Histograma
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
     * [cuantil] (verde) si se han pedido. Vale para las 15 distribuciones (fase 21K).
     */
    fun distribucion(tipo: TipoDistribucion, a: Double, b: Double, x: Double?, cuantil: Double?, c: Double = 0.0): PlotScene? {
        val d = tipo.crear(a, b, c)
        val prim = ArrayList<Primitiva>()
        val ejeY: String
        var lo: Double
        var hi: Double
        if (tipo.discreta) {
            val k0 = d.cuantil(0.001)
            val k1 = d.cuantil(0.999)
            val pasos = (k1 - k0 + 1).coerceAtMost(400.0).toInt()
            val ks = DoubleArray(pasos) { k0 + it }
            val ps = DoubleArray(pasos) { d.densidad(ks[it]) }
            for (i in ks.indices) prim.add(Polilinea(doubleArrayOf(ks[i], ks[i]), doubleArrayOf(0.0, ps[i]), COLOR_BARRA, 3f))
            prim.add(Puntos(ks, ps, COLOR_BARRA, 3.5f))
            lo = ks.first() - 0.5
            hi = ks.last() + 0.5
            ejeY = "P(X = k)"
        } else {
            lo = if (tipo == TipoDistribucion.CHI2 || tipo == TipoDistribucion.EXPONENCIAL) 0.0 else d.cuantil(0.001)
            hi = d.cuantil(0.999)
            if (tipo == TipoDistribucion.UNIFORME || tipo == TipoDistribucion.BETA) { lo = d.cuantil(1e-9); hi = d.cuantil(1 - 1e-9) }
            if (!(hi > lo)) return null
            val n = 400
            val xs = DoubleArray(n + 1) { lo + (hi - lo) * it / n }
            val ys = DoubleArray(xs.size) { d.densidad(xs[it]) }
            // una densidad que tiende a ∞ en un borde (χ² con k < 2, beta o gamma con forma < 1) no se dibuja en ese punto
            for (i in ys.indices) if (!ys[i].isFinite()) ys[i] = Double.NaN
            prim.add(Polilinea(xs, ys, COLOR_BARRA, 2f))
            ejeY = "f(x)"
        }
        x?.let { prim.add(LineaVertical(it, COLOR_MARCA, 1.5f, false)); lo = min(lo, it); hi = max(hi, it) }
        cuantil?.let { if (it.isFinite()) { prim.add(LineaVertical(it, COLOR_CUANTIL, 1.5f, true)); lo = min(lo, it); hi = max(hi, it) } }
        return PlotScene(prim, EjeSpec("x", min = lo, max = hi), EjeSpec(ejeY))
    }

    /** Nube de puntos de dos variables (fase 21J). */
    fun dispersion(x: DoubleArray, y: DoubleArray, nombreX: String, nombreY: String): PlotScene? {
        if (x.isEmpty() || x.size != y.size) return null
        return PlotScene(listOf(Puntos(x, y, COLOR_BARRA, 3.5f)), EjeSpec(nombreX), EjeSpec(nombreY))
    }

    /** Residuos frente a valores ajustados, con la línea del 0 (fase 21J): si el modelo vale, una banda sin forma alrededor del 0. */
    fun residuos(ajustados: DoubleArray, residuos: DoubleArray): PlotScene? {
        if (ajustados.isEmpty()) return null
        return PlotScene(listOf(LineaHorizontal(0.0, COLOR_MARCA, 1.5f, true), Puntos(ajustados, residuos, COLOR_BARRA, 3.5f)), EjeSpec("ajuste"), EjeSpec("residuo"))
    }

    /** Los datos de cada grupo en su columna (x = 1, 2, …) y su media como un trazo horizontal rojo (fase 21J). */
    fun grupos(grupos: List<DoubleArray>, medias: DoubleArray): PlotScene? {
        if (grupos.isEmpty()) return null
        val prim = ArrayList<Primitiva>()
        for ((i, g) in grupos.withIndex()) {
            val x = i + 1.0
            prim.add(Puntos(DoubleArray(g.size) { x }, g, COLOR_BARRA, 3f))
            prim.add(Polilinea(doubleArrayOf(x - 0.3, x + 0.3), doubleArrayOf(medias[i], medias[i]), COLOR_MARCA, 2.5f))
        }
        return PlotScene(prim, EjeSpec("grupo", min = 0.5, max = grupos.size + 0.5), EjeSpec("valor"))
    }

    /** Las réplicas de un bootstrap en un histograma, con el intervalo percentil (verde) y la estimación con los datos (rojo) (fase 21K). */
    fun bootstrap(r: es.rafael.calcnumerica.core.stats.IntervaloBootstrap): PlotScene? {
        val d = (es.rafael.calcnumerica.core.stats.Descriptiva.de(r.replicas) as? es.rafael.calcnumerica.core.common.Resultado.Exito)?.valor ?: return null
        val h = histograma(d.histograma) ?: return null
        val prim = h.primitivas + listOf(
            LineaVertical(r.percentil.first, COLOR_CUANTIL, 1.5f, true), LineaVertical(r.percentil.second, COLOR_CUANTIL, 1.5f, true),
            LineaVertical(r.estimacion, COLOR_MARCA, 1.5f, false),
        )
        return PlotScene(prim, h.ejeX, EjeSpec("réplicas", min = 0.0, max = h.ejeY.max))
    }
}
