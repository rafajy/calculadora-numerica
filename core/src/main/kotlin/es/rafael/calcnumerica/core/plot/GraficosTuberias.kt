package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.physics.FriccionTuberia
import es.rafael.calcnumerica.core.physics.RedTuberias
import es.rafael.calcnumerica.core.physics.Tuberias
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** Gráficas de las tuberías (fase 26N): el diagrama de Moody con el punto y un esquema de la red. */
object GraficosTuberias {
    private val RUGOSIDADES = doubleArrayOf(0.0, 1e-5, 1e-4, 1e-3, 1e-2, 0.05)

    /** El diagrama de Moody (ejes logarítmicos): la recta laminar, Colebrook para varias ε/D y para la de la tubería, y el punto (Re, f). */
    fun moody(t: FriccionTuberia): PlotScene {
        val ctx = ContextoLimitado(Limites.Predeterminados)
        val prim = ArrayList<Primitiva>()
        val reL = DoubleArray(20) { 600.0 * (Tuberias.RE_LAMINAR / 600.0).pow(it / 19.0) }
        prim.add(Polilinea(reL, DoubleArray(reL.size) { 64 / reL[it] }, Graficos2D.COLOR_EJES, 1.6f))
        val reT = DoubleArray(50) { Tuberias.RE_TURBULENTO * (1e8 / Tuberias.RE_TURBULENTO).pow(it / 49.0) }
        for (r in RUGOSIDADES) prim.add(Polilinea(reT, DoubleArray(reT.size) { Tuberias.colebrook(reT[it], r, ctx) ?: Double.NaN }, Graficos2D.COLOR_EJES, 0.9f, discontinua = true))
        if (RUGOSIDADES.none { it == t.rugosidadRelativa }) prim.add(Polilinea(reT, DoubleArray(reT.size) { Tuberias.colebrook(reT[it], t.rugosidadRelativa, ctx) ?: Double.NaN }, Graficos2D.color(0), 1.4f))
        prim.add(Puntos(doubleArrayOf(t.reynolds), doubleArrayOf(t.friccion), Graficos2D.color(1), 6f))
        return PlotScene(prim, EjeSpec("Re", TipoEscala.LOGARITMICA, min = 600.0, max = 1e8), EjeSpec("f", TipoEscala.LOGARITMICA, min = 0.006, max = 0.12))
    }

    /** Un esquema de la red: los nudos en una circunferencia (los depósitos, cuadrados), los tramos con grosor según |Q| y las alturas. */
    fun red(r: RedTuberias): PlotScene {
        val n = r.nudos.size
        val x = DoubleArray(n) { cos(2 * PI * it / n + PI / 2) }
        val y = DoubleArray(n) { sin(2 * PI * it / n + PI / 2) }
        val qmax = max(r.caudales.maxOf { abs(it) }, 1e-300)
        val prim = ArrayList<Primitiva>()
        for ((k, t) in r.tramos.withIndex()) {
            prim.add(Polilinea(doubleArrayOf(x[t.desde], x[t.hasta]), doubleArrayOf(y[t.desde], y[t.hasta]), Graficos2D.color(0), 1f + 5f * (abs(r.caudales[k]) / qmax).toFloat()))
            val mx = 0.5 * (x[t.desde] + x[t.hasta])
            val my = 0.5 * (y[t.desde] + y[t.hasta])
            prim.add(Texto(mx, my, "${k + 1}", Graficos2D.color(1), 10f, Alineacion.CENTRO))
        }
        for (i in 0 until n) {
            val fijo = r.nudos[i].alturaFija != null
            prim.add(Puntos(doubleArrayOf(x[i]), doubleArrayOf(y[i]), if (fijo) 0xFF1565C0.toInt() else Graficos2D.COLOR_EJES, if (fijo) 9f else 6f))
            prim.add(Texto(x[i] * 1.18, y[i] * 1.18, "${r.nudos[i].nombre}: ${"%.2f".formatearRaiz(r.alturas[i]).replace('.', ',')} m", Graficos2D.COLOR_EJES, 10f, Alineacion.CENTRO))
        }
        return PlotScene(prim, EjeSpec("", min = -1.6, max = 1.6), EjeSpec("", min = -1.4, max = 1.4))
    }
}
