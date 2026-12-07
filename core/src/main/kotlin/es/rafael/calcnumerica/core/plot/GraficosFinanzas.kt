package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.finance.CuadroAmortizacion
import es.rafael.calcnumerica.core.finance.ValoracionOpcion

/** La gráfica del módulo «Finanzas» (fase 21F): el capital pendiente tras cada cuota, desde el capital inicial hasta 0. */
object GraficosFinanzas {
    fun pendiente(c: CuadroAmortizacion): PlotScene {
        val n = c.filas.size
        val xs = DoubleArray(n + 1) { it.toDouble() }
        val ys = DoubleArray(n + 1) { if (it == 0) c.capital.toDouble() else c.filas[it - 1].pendiente.toDouble() }
        return PlotScene(listOf(Polilinea(xs, ys, GraficosRaiz.COLOR_CURVA, 2f)), EjeSpec("cuota"), EjeSpec("pendiente"))
    }

    /** Fase 26P: el precio del árbol frente al número de pasos (escala logarítmica en N), con Black–Scholes como recta si es europea. */
    fun convergenciaArbol(v: ValoracionOpcion): PlotScene {
        val x = DoubleArray(v.convergenciaPasos.size) { v.convergenciaPasos[it].toDouble() }
        val prim = ArrayList<Primitiva>()
        if (!v.opcion.americana) prim.add(LineaHorizontal(v.blackScholes, Graficos2D.COLOR_EJES, 1f))
        prim.add(Polilinea(x, v.convergenciaPrecios, Graficos2D.color(0), 2f))
        prim.add(Puntos(x, v.convergenciaPrecios, Graficos2D.color(0), 3.5f))
        return PlotScene(prim, EjeSpec("pasos del árbol", TipoEscala.LOGARITMICA), EjeSpec("precio"))
    }
}
