package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.bio.ComparacionCrecimiento
import es.rafael.calcnumerica.core.bio.Crecimiento
import es.rafael.calcnumerica.core.bio.ModeloCrecimiento
import es.rafael.calcnumerica.core.bio.SimulacionCrecimiento
import es.rafael.calcnumerica.core.bio.SimulacionEcologica
import es.rafael.calcnumerica.core.bio.SimulacionEpidemia
import es.rafael.calcnumerica.core.bio.SimulacionTejido
import es.rafael.calcnumerica.core.reactions.EnsayoEstocastico

/** Gráficas de la biología (fase 24): curvas de crecimiento, su tasa, el ajuste a los datos y los residuos. */
object GraficosBio {
    /** El color fijo de cada modelo (el mismo en todas las gráficas y leyendas). */
    fun color(m: ModeloCrecimiento): Int = Graficos2D.color(m.ordinal)

    fun curvas(s: SimulacionCrecimiento): PlotScene =
        PlotScene(s.curvas.map { (m, c) -> Polilinea(s.t, c.n, color(m), 2f) }, EjeSpec("t"), EjeSpec("N"))

    fun tasas(s: SimulacionCrecimiento): PlotScene =
        PlotScene(listOf(LineaHorizontal(0.0, Graficos2D.COLOR_EJES, 1f, discontinua = false)) + s.curvas.map { (m, c) -> Polilinea(s.t, c.tasa, color(m), 1.8f) }, EjeSpec("t"), EjeSpec("dN/dt"))

    /** Los datos (puntos) y la curva de cada modelo ajustado en 300 puntos. */
    fun ajuste(c: ComparacionCrecimiento): PlotScene {
        val prim = ArrayList<Primitiva>()
        val a = c.t.first()
        val b = c.t.last()
        val malla = DoubleArray(300) { a + (b - a) * it / 299 }
        for (aj in c.ajustes) {
            val p = aj.parametros ?: continue
            prim.add(Polilinea(malla, DoubleArray(malla.size) { Crecimiento.valor(aj.modelo, p, malla[it] - aj.t0) }, color(aj.modelo), if (aj.modelo == c.mejor) 2.6f else 1.5f, discontinua = aj.modelo != c.mejor))
        }
        prim.add(Puntos(c.t, c.n, Graficos2D.COLOR_EJES, 3.5f))
        return PlotScene(prim, EjeSpec("t"), EjeSpec("N"))
    }

    /** Los residuos del modelo [m] frente a t, con la línea del cero; null si no se ajustó. */
    fun residuos(c: ComparacionCrecimiento, m: ModeloCrecimiento): PlotScene? {
        val r = c.ajustes.firstOrNull { it.modelo == m }?.residuos ?: return null
        return PlotScene(listOf(LineaHorizontal(0.0, Graficos2D.COLOR_EJES, 1f, discontinua = false), Puntos(c.t, r, color(m), 3.5f)), EjeSpec("t"), EjeSpec("residuo"))
    }

    /** Las poblaciones frente a t (fase 24E). */
    fun series(s: SimulacionEcologica): PlotScene? = GraficosEdo.estados(s.solucion)

    /** El plano de fases (campo, nulclinas, equilibrios) con la trayectoria simulada y su inicio. */
    fun fases(s: SimulacionEcologica): PlotScene? {
        val p = s.plano ?: return null
        val base = GraficosEdo.planoFases(p, emptyList())
        val y = s.solucion.y
        val xs = DoubleArray(y.size) { y[it][0] }
        val ys = DoubleArray(y.size) { y[it][1] }
        val extra = listOf(Polilinea(xs, ys, Graficos2D.color(1), 1.8f), Puntos(doubleArrayOf(xs[0]), doubleArrayOf(ys[0]), Graficos2D.color(2), 4.5f))
        return PlotScene(base.primitivas + extra, base.ejeX, base.ejeY)
    }

    /** V(t) − V(0) del invariante de Lotka–Volterra; null sin invariante. */
    fun invariante(s: SimulacionEcologica): PlotScene? {
        val v = s.invariante ?: return null
        val t = s.solucion.t
        return PlotScene(listOf(LineaHorizontal(0.0, Graficos2D.COLOR_EJES, 1f, discontinua = false), Polilinea(t, DoubleArray(v.size) { v[it] - v[0] }, Graficos2D.color(4), 1.6f)), EjeSpec("t"), EjeSpec("V − V₀"))
    }

    /** Los compartimentos frente a t (fase 24F), con el pico de I marcado. */
    fun compartimentos(s: SimulacionEpidemia): PlotScene? {
        val base = GraficosEdo.estados(s.solucion) ?: return null
        val extra = s.pico?.let { listOf(Puntos(doubleArrayOf(it.t), doubleArrayOf(it.valor), Graficos2D.COLOR_EJES, 4.5f)) }.orEmpty()
        return PlotScene(base.primitivas + extra, base.ejeX, EjeSpec("personas"))
    }

    /** La incidencia (nuevas infecciones por unidad de tiempo); null en un modelo escrito. */
    fun incidencia(s: SimulacionEpidemia): PlotScene? =
        if (s.incidencia.isEmpty()) null else PlotScene(listOf(Polilinea(s.solucion.t, s.incidencia, Graficos2D.color(3), 2f)), EjeSpec("t"), EjeSpec("incidencia"))

    /** Rₜ con la línea de 1 (el umbral); null sin R₀. */
    fun rt(s: SimulacionEpidemia): PlotScene? {
        val r = s.rt ?: return null
        return PlotScene(listOf(LineaHorizontal(1.0, Graficos2D.COLOR_EJES, 1f, discontinua = true), Polilinea(s.solucion.t, r, Graficos2D.color(4), 2f)), EjeSpec("t"), EjeSpec("Rₜ"))
    }

    /** Una especie [i] de un ensayo estocástico: la banda del 5 % al 95 % (relleno), las primeras trayectorias (finas) y la media (gruesa). */
    fun estocastico(e: EnsayoEstocastico, i: Int): PlotScene {
        val t = e.t
        val prim = ArrayList<Primitiva>()
        val color = Graficos2D.color(i)
        val banda = (color and 0x00FFFFFF) or 0x33000000
        prim.add(Relleno(t + t.reversedArray(), DoubleArray(t.size) { e.p95[it][i] } + DoubleArray(t.size) { e.p05[t.size - 1 - it][i] }, banda))
        for (tr in e.trayectorias) prim.add(Polilinea(t, DoubleArray(t.size) { tr[it][i] }, Graficos2D.COLOR_EJES, 0.8f))
        prim.add(Polilinea(t, DoubleArray(t.size) { e.media[it][i] }, color, 2.4f))
        return PlotScene(prim, EjeSpec("t"), EjeSpec(e.especies[i]))
    }

    /** El área (células), los nacimientos y las muertes acumulados frente al barrido (fase 24H). */
    fun crecimientoTejido(s: SimulacionTejido): PlotScene {
        val k = DoubleArray(s.area.size) { it.toDouble() }
        return PlotScene(
            listOf(
                Polilinea(k, DoubleArray(k.size) { s.area[it].toDouble() }, Graficos2D.color(0), 2.2f),
                Polilinea(k, DoubleArray(k.size) { s.nacimientos[it].toDouble() }, Graficos2D.color(2), 1.6f),
                Polilinea(k, DoubleArray(k.size) { s.muertes[it].toDouble() }, Graficos2D.color(3), 1.6f),
            ),
            EjeSpec("barrido"), EjeSpec("células"),
        )
    }

    /** La compacidad 4πA/P² y (con dos tipos) el índice de mezcla frente al barrido. */
    fun formaTejido(s: SimulacionTejido): PlotScene {
        val k = DoubleArray(s.area.size) { it.toDouble() }
        val prim = arrayListOf<Primitiva>(Polilinea(k, s.compacidad, Graficos2D.color(4), 2f))
        s.mezcla?.let { prim.add(Polilinea(k, it, Graficos2D.color(1), 2f)) }
        return PlotScene(prim, EjeSpec("barrido"), EjeSpec("", min = 0.0))
    }

    /** El histograma de los tamaños de los grupos al final (barras por tamaño, en escala logarítmica de 2 si hay muchos). */
    fun gruposTejido(s: SimulacionTejido): PlotScene? {
        if (s.grupos.isEmpty()) return null
        val maximo = s.grupos.max()
        val clases = if (maximo <= 20) (1..maximo).map { it to it } else generateSequence(1) { it * 2 }.takeWhile { it <= maximo }.map { it to (2 * it - 1) }.toList()
        val prim = ArrayList<Primitiva>()
        for ((n, par) in clases.withIndex()) {
            val (a, b) = par
            val cuenta = s.grupos.count { it in a..b }.toDouble()
            if (cuenta > 0) prim.add(Relleno(doubleArrayOf(n + 0.1, n + 0.9, n + 0.9, n + 0.1), doubleArrayOf(0.0, 0.0, cuenta, cuenta), Graficos2D.color(0)))
        }
        return PlotScene(prim, EjeSpec(if (maximo <= 20) "tamaño − 1" else "clase (tamaños 2ᵏ…2ᵏ⁺¹ − 1)", min = 0.0, max = clases.size.toDouble()), EjeSpec("grupos", min = 0.0))
    }
}
