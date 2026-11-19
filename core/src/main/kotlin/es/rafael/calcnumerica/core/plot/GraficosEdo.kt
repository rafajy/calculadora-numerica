package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.ode.CampoPendientes
import es.rafael.calcnumerica.core.ode.PlanoFases
import es.rafael.calcnumerica.core.ode.SolucionEdo
import es.rafael.calcnumerica.core.ode.TipoEquilibrio
import es.rafael.calcnumerica.core.ode.Trayectoria
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Las gráficas del módulo de EDO (SPEC §13): cada estado frente a t, con el color de [Graficos2D.color] (el mismo que su leyenda en la app). */
object GraficosEdo {
    /** Como mucho se dibujan tantos estados (los demás siguen en la tabla). */
    const val MAX_ESTADOS = 6

    /** Fase 23D: la deriva E(t) − E(t₀) de una cantidad que debería conservarse, con la línea del cero. */
    fun deriva(d: es.rafael.calcnumerica.core.ode.DerivaConservada): PlotScene? {
        if (d.t.size < 2) return null
        return PlotScene(listOf(LineaHorizontal(0.0, Graficos2D.COLOR_EJES, 1f, discontinua = false), Polilinea(d.t, d.deriva, Graficos2D.color(0), 1.5f)), EjeSpec("t"), EjeSpec("E − E₀"))
    }

    fun estados(s: SolucionEdo): PlotScene? {
        val t = s.t
        if (t.size < 2) return null
        val y = s.y
        val prim = (0 until minOf(s.nombres.size, MAX_ESTADOS)).map { i ->
            Polilinea(t, DoubleArray(t.size) { y[it][i] }, Graficos2D.color(i), 2f)
        }
        return PlotScene(prim, EjeSpec("t"), EjeSpec(if (s.nombres.size == 1) s.nombres[0] else "estados"))
    }

    /** El **diagrama de fases**: el estado [j] frente al [i] (el inicio, un punto verde; el final, uno rojo). */
    fun fases(s: SolucionEdo, i: Int, j: Int): PlotScene? {
        val y = s.y
        if (y.size < 2 || i !in s.nombres.indices || j !in s.nombres.indices) return null
        val xs = DoubleArray(y.size) { y[it][i] }
        val ys = DoubleArray(y.size) { y[it][j] }
        return PlotScene(
            listOf(
                Polilinea(xs, ys, Graficos2D.color(0), 2f),
                Puntos(doubleArrayOf(xs.first()), doubleArrayOf(ys.first()), GraficosOpt.COLOR_INICIO, 5f),
                Puntos(doubleArrayOf(xs.last()), doubleArrayOf(ys.last()), GraficosOpt.COLOR_FINAL, 5f),
            ),
            EjeSpec(s.nombres[i]), EjeSpec(s.nombres[j]),
        )
    }

    const val COLOR_CAMPO = 0xFF78909C.toInt()
    const val COLOR_NULCLINA_X = 0xFFEF6C00.toInt()
    const val COLOR_NULCLINA_Y = 0xFF00897B.toInt()
    const val COLOR_TRAYECTORIA = 0xFFC62828.toInt()
    const val COLOR_ESTABLE = 0xFF2E7D32.toInt()
    const val COLOR_INESTABLE = 0xFFD32F2F.toInt()
    const val COLOR_SILLA = 0xFF6A1B9A.toInt()
    const val COLOR_CENTRO = 0xFFEF6C00.toInt()
    const val COLOR_NO_HIPERBOLICO = 0xFF757575.toInt()

    /** El color de un equilibrio: verde si atrae, rojo si repele, morado la silla, naranja el centro y gris si el linealizado no decide. */
    fun colorEquilibrio(t: TipoEquilibrio): Int = when (t) {
        TipoEquilibrio.NODO_ESTABLE, TipoEquilibrio.FOCO_ESTABLE -> COLOR_ESTABLE
        TipoEquilibrio.NODO_INESTABLE, TipoEquilibrio.FOCO_INESTABLE -> COLOR_INESTABLE
        TipoEquilibrio.SILLA -> COLOR_SILLA
        TipoEquilibrio.CENTRO -> COLOR_CENTRO
        TipoEquilibrio.NO_HIPERBOLICO -> COLOR_NO_HIPERBOLICO
    }

    /**
     * El **campo de pendientes** de y′ = f(t, y): un segmento de pendiente f centrado en cada nodo (todos de la misma longitud en pantalla, medida
     * en fracciones de la ventana), las isoclinas f = c con el color de [Graficos2D.color] y las [trayectorias] trazadas. Los ejes son la ventana.
     */
    fun pendientes(c: CampoPendientes, trayectorias: List<Trayectoria>): PlotScene {
        val w = c.ventana
        val n = c.ts.size
        val largo = 0.7 / n
        val sx = ArrayList<Double>(3 * n * n)
        val sy = ArrayList<Double>(3 * n * n)
        for (k in 0 until n * n) {
            val p = c.pendientes[k]
            if (!p.isFinite()) continue
            // dirección (1, p) en fracciones de la ventana
            val fx = 1.0 / (w.xMax - w.xMin)
            val fy = p / (w.yMax - w.yMin)
            val r = hypot(fx, fy)
            val dx = 0.5 * largo * fx / r * (w.xMax - w.xMin)
            val dy = 0.5 * largo * fy / r * (w.yMax - w.yMin)
            val t = c.ts[k % n]
            val y = c.ys[k / n]
            sx.add(t - dx); sy.add(y - dy); sx.add(t + dx); sy.add(y + dy); sx.add(Double.NaN); sy.add(Double.NaN)
        }
        val prim = ArrayList<Primitiva>()
        prim.add(Polilinea(sx.toDoubleArray(), sy.toDoubleArray(), COLOR_CAMPO, 1.2f))
        for ((i, iso) in c.isoclinas.withIndex()) if (iso.xs.isNotEmpty()) prim.add(Polilinea(iso.xs, iso.ys, Graficos2D.color(i), 1.5f, discontinua = true))
        anadirTrayectorias(prim, trayectorias)
        return PlotScene(prim, EjeSpec("t", min = w.xMin, max = w.xMax), EjeSpec(c.nombres[0], min = w.yMin, max = w.yMax))
    }

    /**
     * El **plano de fases**: una flecha de la misma longitud por nodo en la dirección del campo, las nulclinas x′ = 0 (naranja) e y′ = 0 (verde
     * azulado), los equilibrios con el color de su tipo ([colorEquilibrio]) y las [trayectorias] trazadas.
     */
    fun planoFases(p: PlanoFases, trayectorias: List<Trayectoria>): PlotScene {
        val w = p.ventana
        val n = p.xs.size
        val largo = 0.7 / n
        val ax = ArrayList<Double>(7 * n * n)
        val ay = ArrayList<Double>(7 * n * n)
        val anchoX = w.xMax - w.xMin
        val anchoY = w.yMax - w.yMin
        for (k in 0 until n * n) {
            val fx = p.u[k] / anchoX
            val fy = p.v[k] / anchoY
            val r = hypot(fx, fy)
            if (!r.isFinite() || r == 0.0) continue
            val ux = fx / r
            val uy = fy / r
            val x = p.xs[k % n]
            val y = p.ys[k / n]
            val colaX = x - 0.5 * largo * ux * anchoX
            val colaY = y - 0.5 * largo * uy * anchoY
            val puntaX = x + 0.5 * largo * ux * anchoX
            val puntaY = y + 0.5 * largo * uy * anchoY
            ax.add(colaX); ay.add(colaY); ax.add(puntaX); ay.add(puntaY); ax.add(Double.NaN); ay.add(Double.NaN)
            // la punta: dos trazos a ±25° hacia atrás
            for (signo in doubleArrayOf(1.0, -1.0)) {
                val ang = signo * 0.44
                val bx = -(ux * cos(ang) - uy * sin(ang))
                val by = -(ux * sin(ang) + uy * cos(ang))
                ax.add(puntaX + 0.35 * largo * bx * anchoX); ay.add(puntaY + 0.35 * largo * by * anchoY)
                ax.add(puntaX); ay.add(puntaY)
            }
            ax.add(Double.NaN); ay.add(Double.NaN)
        }
        val prim = ArrayList<Primitiva>()
        prim.add(Polilinea(ax.toDoubleArray(), ay.toDoubleArray(), COLOR_CAMPO, 1.1f))
        if (p.nulclinaX.xs.isNotEmpty()) prim.add(Polilinea(p.nulclinaX.xs, p.nulclinaX.ys, COLOR_NULCLINA_X, 1.8f, discontinua = true))
        if (p.nulclinaY.xs.isNotEmpty()) prim.add(Polilinea(p.nulclinaY.xs, p.nulclinaY.ys, COLOR_NULCLINA_Y, 1.8f, discontinua = true))
        anadirTrayectorias(prim, trayectorias)
        for (t in TipoEquilibrio.entries) {
            val es = p.equilibrios.filter { it.tipo == t }
            if (es.isNotEmpty()) prim.add(Puntos(DoubleArray(es.size) { es[it].x }, DoubleArray(es.size) { es[it].y }, colorEquilibrio(t), 5f))
        }
        return PlotScene(prim, EjeSpec(p.nombres[0], min = w.xMin, max = w.xMax), EjeSpec(p.nombres[1], min = w.yMin, max = w.yMax))
    }

    private fun anadirTrayectorias(prim: MutableList<Primitiva>, trayectorias: List<Trayectoria>) {
        for (t in trayectorias) {
            prim.add(Polilinea(t.xs, t.ys, COLOR_TRAYECTORIA, 2f))
            val k = t.ts.indexOfFirst { it >= t.inicio }.coerceAtLeast(0)
            prim.add(Puntos(doubleArrayOf(t.xs[k]), doubleArrayOf(t.ys[k]), COLOR_TRAYECTORIA, 4f))
        }
    }
}
