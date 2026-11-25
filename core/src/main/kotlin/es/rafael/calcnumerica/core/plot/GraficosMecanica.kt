package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.physics.DoblePendulo
import es.rafael.calcnumerica.core.physics.PenduloSimple
import es.rafael.calcnumerica.core.physics.Proyectil
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max

/** Gráficas de la mecánica (fase 26D): el período frente a la amplitud, θ(t), el doble péndulo (fotogramas, separación, energía) y el proyectil. */
object GraficosMecanica {
    /** T/T₀ frente a la amplitud en grados, con el punto de la amplitud pedida. */
    fun periodoAmplitud(p: PenduloSimple, theta0: Double): PlotScene = PlotScene(
        listOf(
            LineaHorizontal(1.0, Graficos2D.COLOR_EJES, 1f),
            Polilinea(p.amplitudes, p.cocientes, Graficos2D.color(0), 2f),
            Puntos(doubleArrayOf(theta0 * 180 / PI), doubleArrayOf(p.cociente), Graficos2D.color(1), 5f),
        ),
        EjeSpec("θ₀ (°)"), EjeSpec("T/T₀", min = 0.9, max = max(1.2, minOf(p.cocientes.max(), p.cociente * 1.1))),
    )

    /** θ(t) y θ′(t). */
    fun angulo(p: PenduloSimple): PlotScene = PlotScene(
        listOf(LineaHorizontal(0.0, Graficos2D.COLOR_EJES, 1f, discontinua = false), Polilinea(p.t, p.theta, Graficos2D.color(0), 2f), Polilinea(p.t, p.omega, Graficos2D.color(1), 1.5f, discontinua = true)),
        EjeSpec("t"), EjeSpec("θ, θ′"),
    )

    /** El fotograma [k] del doble péndulo: las varillas, las masas y la estela de la segunda (los [estela] fotogramas anteriores). */
    fun fotograma(d: DoblePendulo, k: Int, estela: Int = 150): PlotScene {
        val r = (d.parametros.l1 + d.parametros.l2) * 1.1
        val desde = max(0, k - estela)
        val xs = DoubleArray(k - desde + 1) { d.x2(desde + it) }
        val ys = DoubleArray(k - desde + 1) { d.y2(desde + it) }
        return PlotScene(
            listOf(
                Polilinea(xs, ys, Graficos2D.color(2), 1.2f),
                Polilinea(doubleArrayOf(0.0, d.x1(k), d.x2(k)), doubleArrayOf(0.0, d.y1(k), d.y2(k)), Graficos2D.COLOR_EJES, 2.5f),
                Puntos(doubleArrayOf(0.0), doubleArrayOf(0.0), Graficos2D.COLOR_EJES, 3f),
                Puntos(doubleArrayOf(d.x1(k), d.x2(k)), doubleArrayOf(d.y1(k), d.y2(k)), Graficos2D.color(0), 7f),
            ),
            EjeSpec("x", min = -r, max = r), EjeSpec("y", min = -r, max = r),
        )
    }

    /** La separación de las dos trayectorias vecinas en escala logarítmica. */
    fun separacion(d: DoblePendulo): PlotScene? {
        val idx = d.separacion.indices.filter { d.separacion[it] > 0 }
        if (idx.size < 2) return null
        return PlotScene(
            listOf(Polilinea(DoubleArray(idx.size) { d.t[idx[it]] }, DoubleArray(idx.size) { d.separacion[idx[it]] }, Graficos2D.color(3), 1.8f)),
            EjeSpec("t"), EjeSpec("separación", TipoEscala.LOGARITMICA),
        )
    }

    /** E(t)/E₀ − 1 (relativa a la escala de la energía). */
    fun energia(d: DoblePendulo): PlotScene {
        val m = max(d.derivaEnergia.maxOf { abs(it) }, 1e-16)
        return PlotScene(listOf(LineaHorizontal(0.0, Graficos2D.COLOR_EJES, 1f, discontinua = false), Polilinea(d.t, d.derivaEnergia, Graficos2D.color(4), 1.5f)), EjeSpec("t"), EjeSpec("ΔE relativa", min = -1.1 * m, max = 1.1 * m))
    }

    /** La trayectoria con el ángulo pedido (continua) y la de alcance máximo (discontinua). */
    fun trayectorias(p: Proyectil): PlotScene = PlotScene(
        listOf(LineaHorizontal(0.0, Graficos2D.COLOR_EJES, 1f, discontinua = false), Polilinea(p.x, p.y, Graficos2D.color(0), 2.2f), Polilinea(p.xOptima, p.yOptima, Graficos2D.color(1), 1.6f, discontinua = true)),
        EjeSpec("x"), EjeSpec("y", min = 0.0),
    )

    /** El alcance frente al ángulo en grados, con el máximo. */
    fun alcanceAngulo(p: Proyectil): PlotScene {
        val validos = p.angulos.indices.filter { p.alcances[it].isFinite() }
        return PlotScene(
            listOf(
                Polilinea(DoubleArray(validos.size) { p.angulos[validos[it]] }, DoubleArray(validos.size) { p.alcances[validos[it]] }, Graficos2D.color(0), 2f),
                Puntos(doubleArrayOf(p.anguloOptimo * 180 / PI), doubleArrayOf(p.alcanceMaximo), Graficos2D.color(1), 5f),
            ),
            EjeSpec("α (°)"), EjeSpec("alcance", min = 0.0),
        )
    }
}
