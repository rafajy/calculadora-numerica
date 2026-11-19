package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.physics.ModosNormales
import es.rafael.calcnumerica.core.physics.OrbitasNCuerpos
import es.rafael.calcnumerica.core.physics.RespuestaFrecuencia
import es.rafael.calcnumerica.core.physics.RespuestaOsciladores
import kotlin.math.max

/** Gráficas de la física (fase 23): formas modales, respuesta temporal, energía y curva de resonancia de los osciladores acoplados. */
object GraficosFisica {
    const val MAX_CURVAS = 6

    /**
     * Las formas de los primeros modos: el desplazamiento de cada masa (en el eje x, su número) con los extremos fijos a 0 en las posiciones 0 y
     * n + 1 si [izquierdaFija]/[derechaFija].
     */
    fun formasModales(m: ModosNormales, izquierdaFija: Boolean, derechaFija: Boolean): PlotScene? {
        val n = m.modos.filas
        if (n < 1) return null
        val prim = ArrayList<Primitiva>()
        prim.add(LineaHorizontal(0.0, Graficos2D.COLOR_EJES, 1f, discontinua = false))
        for (j in 0 until minOf(MAX_CURVAS, m.modos.columnas)) {
            val xs = ArrayList<Double>()
            val ys = ArrayList<Double>()
            if (izquierdaFija) { xs.add(0.0); ys.add(0.0) }
            for (i in 0 until n) { xs.add(i + 1.0); ys.add(m.modos[i, j]) }
            if (derechaFija) { xs.add(n + 1.0); ys.add(0.0) }
            prim.add(Polilinea(xs.toDoubleArray(), ys.toDoubleArray(), Graficos2D.color(j), 2f))
            prim.add(Puntos(DoubleArray(n) { it + 1.0 }, DoubleArray(n) { m.modos[it, j] }, Graficos2D.color(j), 3.5f))
        }
        return PlotScene(prim, EjeSpec("masa"), EjeSpec("φ"))
    }

    /** qᵢ(t) de las primeras masas. */
    fun desplazamientos(r: RespuestaOsciladores): PlotScene? {
        if (r.t.size < 2) return null
        val n = r.q[0].size
        val prim = (0 until minOf(n, MAX_CURVAS)).map { i -> Polilinea(r.t, DoubleArray(r.t.size) { r.q[it][i] }, Graficos2D.color(i), 1.6f) }
        return PlotScene(prim, EjeSpec("t"), EjeSpec("q"))
    }

    /** La energía total (gris) y, sin amortiguamiento, la de cada modo (con el color de su modo). */
    fun energia(r: RespuestaOsciladores): PlotScene? {
        if (r.t.size < 2) return null
        val prim = ArrayList<Primitiva>()
        r.energiaModal?.let { em -> for (j in 0 until minOf(em[0].size, MAX_CURVAS)) prim.add(Polilinea(r.t, DoubleArray(r.t.size) { em[it][j] }, Graficos2D.color(j), 1.4f)) }
        prim.add(Polilinea(r.t, r.energia, GraficosEspectrales.COLOR_POTENCIAL, 2f))
        return PlotScene(prim, EjeSpec("t"), EjeSpec("E", min = 0.0, max = max(1e-300, r.energia.maxOrNull() ?: 1.0) * 1.1))
    }

    /** |Qᵢ(ω)| en escala logarítmica, con las ω de los picos como verticales discontinuas. */
    fun resonancia(r: RespuestaFrecuencia): PlotScene? {
        if (r.omega.size < 2) return null
        val n = r.amplitud[0].size
        val prim = ArrayList<Primitiva>()
        for (i in 0 until minOf(n, MAX_CURVAS)) prim.add(Polilinea(r.omega, DoubleArray(r.omega.size) { r.amplitud[it][i].takeIf { a -> a > 0 } ?: Double.NaN }, Graficos2D.color(i), 1.6f))
        for (p in r.picos.take(12)) prim.add(LineaVertical(p, Graficos2D.COLOR_ASINTOTA, 1f, discontinua = true))
        return PlotScene(prim, EjeSpec("ω"), EjeSpec("|Q|", TipoEscala.LOGARITMICA))
    }

    /**
     * Fase 23F: las órbitas en el plano de los ejes [ejeX] e [ejeY] (0 = x, 1 = y, 2 = z), cada cuerpo con su color, el punto de partida hueco y
     * el final relleno. Los dos ejes tienen el MISMO rango (una circunferencia se ve redonda si el gráfico es cuadrado).
     */
    fun orbitas(o: OrbitasNCuerpos, ejeX: Int = 0, ejeY: Int = 1): PlotScene? {
        if (o.t.size < 2) return null
        val d = o.dimension
        val prim = ArrayList<Primitiva>()
        var xmin = Double.POSITIVE_INFINITY; var xmax = Double.NEGATIVE_INFINITY; var ymin = Double.POSITIVE_INFINITY; var ymax = Double.NEGATIVE_INFINITY
        for (b in 0 until o.n) {
            val xs = DoubleArray(o.t.size) { o.posiciones[it][b * d + ejeX] }
            val ys = DoubleArray(o.t.size) { o.posiciones[it][b * d + ejeY] }
            for (k in xs.indices) { xmin = minOf(xmin, xs[k]); xmax = maxOf(xmax, xs[k]); ymin = minOf(ymin, ys[k]); ymax = maxOf(ymax, ys[k]) }
            val color = Graficos2D.color(b)
            prim.add(Polilinea(xs, ys, color, 1.5f))
            prim.add(Puntos(doubleArrayOf(xs[0]), doubleArrayOf(ys[0]), color, 3f))
            prim.add(Puntos(doubleArrayOf(xs.last()), doubleArrayOf(ys.last()), color, 5f))
        }
        val lado = maxOf(xmax - xmin, ymax - ymin, 1e-300) * 0.55
        val cx = 0.5 * (xmin + xmax); val cy = 0.5 * (ymin + ymax)
        val nombre = listOf("x", "y", "z")
        return PlotScene(prim, EjeSpec(nombre[ejeX], min = cx - lado, max = cx + lado), EjeSpec(nombre[ejeY], min = cy - lado, max = cy + lado))
    }

    /** Fase 23F: la variación relativa de la energía (E − E₀)/|E₀| y del momento angular (L − L₀)/|L₀| a lo largo del tiempo. */
    fun conservacion(o: OrbitasNCuerpos): PlotScene? {
        if (o.t.size < 2) return null
        val e0 = o.energia[0]; val l0 = o.momentoAngular[0]
        val prim = ArrayList<Primitiva>()
        prim.add(LineaHorizontal(0.0, Graficos2D.COLOR_EJES, 1f, discontinua = false))
        if (e0 != 0.0) prim.add(Polilinea(o.t, DoubleArray(o.t.size) { (o.energia[it] - e0) / kotlin.math.abs(e0) }, Graficos2D.color(0), 1.5f))
        if (l0 != 0.0) prim.add(Polilinea(o.t, DoubleArray(o.t.size) { (o.momentoAngular[it] - l0) / kotlin.math.abs(l0) }, Graficos2D.color(1), 1.5f))
        return PlotScene(prim, EjeSpec("t"), EjeSpec("ΔE/|E₀|, ΔL/|L₀|"))
    }
}
