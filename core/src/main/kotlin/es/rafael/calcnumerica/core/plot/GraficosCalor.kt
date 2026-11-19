package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.physics.SolucionCalorFisico
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Gráficas del calor físico (fase 24B): el perfil T(x, t) de un instante (para animarlo), la energía frente al tiempo y el flujo final. */
object GraficosCalor {
    /** El mínimo y el máximo de T en toda la evolución, con margen: la ventana fija de la animación. */
    fun ventana(s: SolucionCalorFisico): Pair<Double, Double> {
        var lo = Double.POSITIVE_INFINITY
        var hi = Double.NEGATIVE_INFINITY
        for (p in s.perfiles) for (v in p) { lo = min(lo, v); hi = max(hi, v) }
        if (!lo.isFinite()) return -1.0 to 1.0
        val alto = max(hi - lo, 1e-9 * max(max(abs(lo), abs(hi)), 1e-300))
        return lo - 0.08 * alto to hi + 0.08 * alto
    }

    /** El perfil del instante [k] sobre el inicial (gris, discontinuo). */
    fun perfil(s: SolucionCalorFisico, k: Int, ventana: Pair<Double, Double> = ventana(s)): PlotScene {
        val i = k.coerceIn(0, s.perfiles.size - 1)
        val prim = ArrayList<Primitiva>()
        if (i > 0) prim.add(Polilinea(s.x, s.perfiles[0], GraficosEdp.COLOR_INICIAL, 1.5f, discontinua = true))
        prim.add(Polilinea(s.x, s.perfiles[i], Graficos2D.color(1), 2.5f))
        return PlotScene(prim, EjeSpec("x (m)", min = s.x.first(), max = s.x.last()), EjeSpec(if (s.kelvin) "T (K)" else "T (°C)", min = ventana.first, max = ventana.second))
    }

    /** ΔE(t) (continua) y el calor entrado Q(t) (discontinua): deben coincidir. */
    fun energia(s: SolucionCalorFisico): PlotScene? {
        if (s.tiempos.size < 2) return null
        return PlotScene(
            listOf(Polilinea(s.tiempos, s.energia, Graficos2D.color(0), 2.2f), Polilinea(s.tiempos, s.calorEntrado, Graficos2D.color(3), 1.6f, discontinua = true)),
            EjeSpec("t (s)"), EjeSpec("J/m²"),
        )
    }

    /** Los flujos que entran por cada extremo frente al tiempo. */
    fun flujos(s: SolucionCalorFisico): PlotScene? {
        if (s.tiempos.size < 2) return null
        return PlotScene(
            listOf(LineaHorizontal(0.0, Graficos2D.COLOR_EJES, 1f, discontinua = false), Polilinea(s.tiempos, s.flujoIzquierda, Graficos2D.color(0), 1.8f), Polilinea(s.tiempos, s.flujoDerecha, Graficos2D.color(2), 1.8f)),
            EjeSpec("t (s)"), EjeSpec("W/m²"),
        )
    }

    /** q(x) = −k·∂T/∂x al final. */
    fun flujoFinal(s: SolucionCalorFisico): PlotScene =
        PlotScene(listOf(LineaHorizontal(0.0, Graficos2D.COLOR_EJES, 1f, discontinua = false), Polilinea(s.x, s.flujoFinal, Graficos2D.color(4), 2f)), EjeSpec("x (m)"), EjeSpec("q (W/m²)"))
}
