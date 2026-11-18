package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.finance.CuadroAmortizacion

/** La gráfica del módulo «Finanzas» (fase 21F): el capital pendiente tras cada cuota, desde el capital inicial hasta 0. */
object GraficosFinanzas {
    fun pendiente(c: CuadroAmortizacion): PlotScene {
        val n = c.filas.size
        val xs = DoubleArray(n + 1) { it.toDouble() }
        val ys = DoubleArray(n + 1) { if (it == 0) c.capital.toDouble() else c.filas[it - 1].pendiente.toDouble() }
        return PlotScene(listOf(Polilinea(xs, ys, GraficosRaiz.COLOR_CURVA, 2f)), EjeSpec("cuota"), EjeSpec("pendiente"))
    }
}
