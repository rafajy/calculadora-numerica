package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.physics.BordeFresnel
import es.rafael.calcnumerica.core.physics.Difraccion
import es.rafael.calcnumerica.core.physics.RefraccionSnell
import es.rafael.calcnumerica.core.physics.SistemaParaxial
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.tan

/** Gráficas de la óptica (fase 26K). */
object GraficosOptica {
    private const val GRIS = 0xFF757575.toInt()
    private const val ROJO = 0xFFC62828.toInt()
    private const val VERDE = 0xFF2E7D32.toInt()

    /** El diagrama de rayos: el eje, los elementos (verticales), el objeto (verde), la imagen (roja) y los rayos (los virtuales, discontinuos). */
    fun diagrama(s: SistemaParaxial): PlotScene {
        val prim = ArrayList<Primitiva>()
        prim.add(LineaHorizontal(0.0, GRIS, 1f))
        for (z in s.posiciones) prim.add(LineaVertical(z, GRIS, 1.5f, discontinua = false))
        if (s.longitud > 0) prim.add(LineaVertical(s.longitud, GRIS, 1.5f, discontinua = false))
        for ((k, r) in s.rayos.withIndex()) prim.add(Polilinea(r.z, r.y, Graficos2D.color(if (r.virtual) 4 else k / (if (s.imagen != null && s.imagen < 0) 2 else 1) % 3), if (r.virtual) 1f else 1.4f, discontinua = r.virtual))
        prim.add(Polilinea(doubleArrayOf(-s.objeto, -s.objeto), doubleArrayOf(0.0, s.altura), VERDE, 3f))
        val im = s.imagen
        val m = s.aumento
        if (im != null && m != null && abs(im) < 1e6 * max(s.objeto, 1.0)) prim.add(Polilinea(doubleArrayOf(s.longitud + im, s.longitud + im), doubleArrayOf(0.0, s.altura * m), ROJO, 3f, discontinua = im < 0))
        return PlotScene(prim, EjeSpec("z (eje óptico)"), EjeSpec("y"))
    }

    /** El rayo atravesando las capas (de espesor 1, la primera arriba), con el reflejado en la primera interfaz y la normal. */
    fun snell(r: RefraccionSnell): PlotScene {
        val prim = ArrayList<Primitiva>()
        val capas = r.indices.size
        for (i in 0 until capas - 1) prim.add(LineaHorizontal(-i.toDouble(), GRIS, 1f, discontinua = false))
        prim.add(LineaVertical(0.0, GRIS, 1f))
        val xs = ArrayList<Double>()
        val ys = ArrayList<Double>()
        val t0 = tan(Math.toRadians(r.angulos[0]))
        xs.add(-t0); ys.add(1.0)
        xs.add(0.0); ys.add(0.0)
        var x = 0.0
        for (i in 1 until r.angulos.size) {
            if (i == capas - 1) { x += tan(Math.toRadians(r.angulos[i])); xs.add(x); ys.add(-(i - 1).toDouble() - 1); break }
            x += tan(Math.toRadians(r.angulos[i]))
            xs.add(x); ys.add(-i.toDouble())
        }
        // reflexión total: el rayo vuelve hacia arriba en la última capa a la que llegó
        r.reflexionTotalEn?.let { k ->
            val tk = tan(Math.toRadians(r.angulos[k]))
            val y0 = -k.toDouble()
            xs.add(xs.last() + tk); ys.add(y0 + 1)
        }
        prim.add(Polilinea(xs.toDoubleArray(), ys.toDoubleArray(), Graficos2D.color(0), 2f))
        if (r.reflexionTotalEn != 0) prim.add(Polilinea(doubleArrayOf(0.0, t0), doubleArrayOf(0.0, 1.0), Graficos2D.color(1), 1f, discontinua = true))
        for ((i, n) in r.indices.withIndex()) prim.add(Texto(-1.6, 0.5 - i, "n = ${"%.4g".formatearRaiz(n).replace('.', ',')}", GRIS, 11f, Alineacion.IZQUIERDA))
        return PlotScene(prim, EjeSpec("x", min = -2.0, max = 2.5), EjeSpec("", min = -(capas - 1).toDouble() - 0.2, max = 1.1))
    }

    /** I/I₀ frente al ángulo, con los mínimos de la rendija y los órdenes de la red marcados (a los dos lados). */
    fun difraccion(d: Difraccion): PlotScene {
        val prim = ArrayList<Primitiva>()
        for (m in d.minimos) { prim.add(LineaVertical(m, GRIS, 0.8f)); prim.add(LineaVertical(-m, GRIS, 0.8f)) }
        for (o in d.ordenes) { prim.add(LineaVertical(o, ROJO, 0.8f)); if (o > 0) prim.add(LineaVertical(-o, ROJO, 0.8f)) }
        prim.add(Polilinea(d.angulos, d.intensidad, Graficos2D.color(0), 1.6f))
        return PlotScene(prim, EjeSpec("θ (°)"), EjeSpec("I/I₀", min = 0.0))
    }

    /** I/I₀ frente a x en la pantalla, con el borde de la sombra (x = 0), la intensidad libre (1) y el cuarto del borde. */
    fun borde(b: BordeFresnel): PlotScene {
        val prim = listOf(
            LineaVertical(0.0, GRIS, 1f), LineaHorizontal(1.0, GRIS, 1f), LineaHorizontal(0.25, GRIS, 0.8f),
            Polilinea(b.x, b.intensidad, Graficos2D.color(0), 1.8f),
            Puntos(doubleArrayOf(b.xMaximo), doubleArrayOf(b.iMaximo), ROJO, 5f),
        )
        return PlotScene(prim, EjeSpec("x en la pantalla"), EjeSpec("I/I₀", min = 0.0))
    }
}
