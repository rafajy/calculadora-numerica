package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.roots.FuncionEscalar

/** Dónde se evalúa f en cada subintervalo, o los trapecios. */
enum class TipoRiemann { IZQUIERDA, DERECHA, PUNTO_MEDIO, TRAPECIOS }

/**
 * Sumas de Riemann (fase 21G; Stewart, cap. 5.1): n subintervalos iguales de [a, b]. Izquierda y derecha tienen error O(h); punto medio y
 * trapecios, O(h²). La escena dibuja cada rectángulo (o trapecio) relleno y la curva encima.
 */
object SumasRiemann {
    const val MAX_N = 10_000
    const val COLOR_RECTANGULO = 0x5546A0E6
    const val COLOR_CURVA = GraficosRaiz.COLOR_CURVA

    fun suma(f: FuncionEscalar, a: Double, b: Double, n: Int, tipo: TipoRiemann): Double {
        require(n in 1..MAX_N) { "n debe estar entre 1 y $MAX_N" }
        val h = (b - a) / n
        var s = 0.0
        for (i in 0 until n) {
            val x0 = a + i * h
            val x1 = if (i == n - 1) b else a + (i + 1) * h
            s += when (tipo) {
                TipoRiemann.IZQUIERDA -> f.evaluar(x0)
                TipoRiemann.DERECHA -> f.evaluar(x1)
                TipoRiemann.PUNTO_MEDIO -> f.evaluar((x0 + x1) / 2)
                TipoRiemann.TRAPECIOS -> (f.evaluar(x0) + f.evaluar(x1)) / 2
            } * (x1 - x0)
        }
        return s
    }

    fun escena(f: FuncionEscalar, a: Double, b: Double, n: Int, tipo: TipoRiemann): PlotScene {
        val h = (b - a) / n
        val figuras = ArrayList<Primitiva>(n + 1)
        for (i in 0 until n) {
            val x0 = a + i * h
            val x1 = if (i == n - 1) b else a + (i + 1) * h
            val (y0, y1) = when (tipo) {
                TipoRiemann.IZQUIERDA -> f.evaluar(x0).let { it to it }
                TipoRiemann.DERECHA -> f.evaluar(x1).let { it to it }
                TipoRiemann.PUNTO_MEDIO -> f.evaluar((x0 + x1) / 2).let { it to it }
                TipoRiemann.TRAPECIOS -> f.evaluar(x0) to f.evaluar(x1)
            }
            figuras.add(Relleno(doubleArrayOf(x0, x0, x1, x1), doubleArrayOf(0.0, y0, y1, 0.0), COLOR_RECTANGULO))
        }
        val m = 400
        val xs = DoubleArray(m + 1) { a + (b - a) * it / m }
        figuras.add(Polilinea(xs, DoubleArray(m + 1) { f.evaluar(xs[it]) }, COLOR_CURVA, 2f))
        return PlotScene(figuras, EjeSpec("x"), EjeSpec("y"))
    }
}
