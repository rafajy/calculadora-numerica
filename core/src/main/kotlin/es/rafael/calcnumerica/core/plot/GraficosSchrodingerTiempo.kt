package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.physics.EvolucionSchrodinger
import kotlin.math.abs
import kotlin.math.max

/** Gráficas de Schrödinger dependiente del tiempo (fase 26J): los fotogramas de |ψ|² y Re ψ sobre V, y los observables. */
object GraficosSchrodingerTiempo {
    /** El fotograma [k]: |ψ|² (continua), Re ψ (discontinua, reescalada a la altura de |ψ|²) y V reescalado (gris), con la misma escala todo el rato. */
    fun fotograma(e: EvolucionSchrodinger, k: Int): PlotScene {
        val maxDens = e.densidades.maxOf { it.max() }.coerceAtLeast(1e-300)
        val maxRe = e.reales.maxOf { r -> r.maxOf { abs(it) } }.coerceAtLeast(1e-300)
        val maxV = e.v.maxOf { abs(it) }
        val prim = ArrayList<Primitiva>()
        if (maxV > 0) prim.add(Polilinea(e.x, DoubleArray(e.x.size) { e.v[it] / maxV * maxDens * 0.9 }, Graficos2D.COLOR_EJES, 1.6f))
        prim.add(Polilinea(e.x, DoubleArray(e.x.size) { e.reales[k][it] / maxRe * maxDens }, Graficos2D.color(1), 1f, discontinua = true))
        prim.add(Polilinea(e.x, e.densidades[k], Graficos2D.color(0), 2f))
        prim.add(LineaVertical(e.umbralTransmision, 0xFF2E7D32.toInt(), 1f))
        return PlotScene(prim, EjeSpec("x", min = e.x.first(), max = e.x.last()), EjeSpec("|ψ|²", min = -maxDens, max = maxDens * 1.05))
    }

    /** ⟨x⟩(t) con la banda ⟨x⟩ ± σₓ. */
    fun posicion(e: EvolucionSchrodinger): PlotScene = PlotScene(
        listOf(
            Polilinea(e.t, DoubleArray(e.t.size) { e.posicion[it] + e.anchura[it] }, Graficos2D.color(0), 1f, discontinua = true),
            Polilinea(e.t, DoubleArray(e.t.size) { e.posicion[it] - e.anchura[it] }, Graficos2D.color(0), 1f, discontinua = true),
            Polilinea(e.t, e.posicion, Graficos2D.color(0), 2f),
        ),
        EjeSpec("t"), EjeSpec("⟨x⟩ ± σ"),
    )

    /** La norma y la probabilidad a la derecha del punto elegido frente a t. */
    fun probabilidades(e: EvolucionSchrodinger): PlotScene = PlotScene(
        listOf(Polilinea(e.t, e.norma, Graficos2D.color(2), 1.8f), Polilinea(e.t, e.derecha, Graficos2D.color(3), 2f)),
        EjeSpec("t"), EjeSpec("probabilidad", min = 0.0, max = max(1.05, e.norma.max() * 1.05)),
    )
}
