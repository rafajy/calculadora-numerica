package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.physics.BarridoIsing
import es.rafael.calcnumerica.core.physics.Caminatas
import es.rafael.calcnumerica.core.physics.MonteCarloFisico
import es.rafael.calcnumerica.core.physics.Percolacion
import es.rafael.calcnumerica.core.physics.SimulacionIsing

/** Gráficas de la física estadística (fase 26M). */
object GraficosMC {
    private const val ARRIBA = 0xFF283593.toInt()
    private const val ABAJO = 0xFFE8EAF6.toInt()
    private const val VACIO = 0xFFFAFAFA.toInt()
    private const val ROJO = 0xFFC62828.toInt()
    private const val GRIS = 0xFF757575.toInt()

    /** Los espines del fotograma [k] (+1 oscuros, −1 claros). */
    fun espines(s: SimulacionIsing, k: Int): PlotScene {
        val l = s.lado
        val f = s.fotogramas[k]
        val colores = IntArray(l * l) { if (f[it] > 0) ARRIBA else ABAJO }
        return PlotScene(listOf(Rejilla(0.0, l.toDouble(), 0.0, l.toDouble(), l, l, colores)), EjeSpec("", min = 0.0, max = l.toDouble()), EjeSpec("", min = 0.0, max = l.toDouble()))
    }

    /** m(t) y e(t) por espín frente a los barridos. */
    fun series(s: SimulacionIsing): PlotScene {
        val t = DoubleArray(s.m.size) { it.toDouble() }
        return PlotScene(listOf(LineaHorizontal(0.0, GRIS, 0.8f), Polilinea(t, s.m, Graficos2D.color(0), 1.6f), Polilinea(t, s.e, Graficos2D.color(1), 1.6f)), EjeSpec("barrido"), EjeSpec("m (azul) y e (naranja)"))
    }

    /** Un observable del barrido con sus barras de error, T_c marcada y, para M, la curva de Onsager–Yang. [cual]: 0 M, 1 C, 2 χ, 3 E. */
    fun barrido(b: BarridoIsing, cual: Int): PlotScene {
        val (y, err) = when (cual) { 0 -> b.m to b.mError; 1 -> b.c to b.cError; 2 -> b.chi to b.chiError; else -> b.e to b.eError }
        val prim = arrayListOf<Primitiva>(LineaVertical(MonteCarloFisico.TC, GRIS, 1f))
        if (cual == 0) {
            val t0 = b.t.min()
            val t1 = minOf(b.t.max(), MonteCarloFisico.TC * (1 - 1e-9))
            if (t1 > t0) {
                val ts = DoubleArray(200) { t0 + (t1 - t0) * it / 199 }
                prim.add(Polilinea(ts, DoubleArray(ts.size) { MonteCarloFisico.onsager(ts[it]) ?: 0.0 }, ROJO, 1.2f, discontinua = true))
            }
        }
        for (i in b.t.indices) prim.add(Polilinea(doubleArrayOf(b.t[i], b.t[i]), doubleArrayOf(y[i] - err[i], y[i] + err[i]), Graficos2D.color(cual), 1.2f))
        prim.add(Polilinea(b.t, y, Graficos2D.color(cual), 1.2f))
        prim.add(Puntos(b.t, y, Graficos2D.color(cual), 3.5f))
        if (cual == 1) prim.add(LineaVertical(b.tPico, ROJO, 1f))
        val etiqueta = when (cual) { 0 -> "⟨|m|⟩"; 1 -> "C"; 2 -> "χ"; else -> "⟨e⟩" }
        return PlotScene(prim, EjeSpec("T"), EjeSpec(etiqueta, min = if (cual == 3) null else 0.0))
    }

    /** ⟨r²⟩ frente a n con la recta teórica r² = n. */
    fun r2(c: Caminatas): PlotScene {
        val paso = maxOf(1, c.pasos / 400)
        val idx = (0..c.pasos step paso).toList()
        val n = DoubleArray(idx.size) { idx[it].toDouble() }
        val y = DoubleArray(idx.size) { c.r2[idx[it]] }
        return PlotScene(listOf(Polilinea(doubleArrayOf(0.0, c.pasos.toDouble()), doubleArrayOf(0.0, c.pasos.toDouble()), ROJO, 1f, discontinua = true), Polilinea(n, y, Graficos2D.color(0), 1.8f)), EjeSpec("n (pasos)"), EjeSpec("⟨r²⟩"))
    }

    /** Las primeras trayectorias (2D: y frente a x; 1D: x frente a n) o, en 3D, los puntos finales proyectados en (x, y). */
    fun trayectorias(c: Caminatas): PlotScene {
        if (c.dimension == 3 || c.trayectorias.isEmpty()) {
            val f = c.finales
            return PlotScene(listOf(Puntos(DoubleArray(f.size) { f[it][0].toDouble() }, DoubleArray(f.size) { f[it][1].toDouble() }, Graficos2D.color(0), 2f)), EjeSpec("x final"), EjeSpec("y final"))
        }
        val prim = c.trayectorias.mapIndexed { k, tr ->
            if (c.dimension == 1) Polilinea(DoubleArray(tr.size) { it.toDouble() }, DoubleArray(tr.size) { tr[it][0].toDouble() }, Graficos2D.color(k), 1f)
            else Polilinea(DoubleArray(tr.size) { tr[it][0].toDouble() }, DoubleArray(tr.size) { tr[it][1].toDouble() }, Graficos2D.color(k), 1f)
        }
        return if (c.dimension == 1) PlotScene(prim, EjeSpec("n"), EjeSpec("x")) else PlotScene(prim, EjeSpec("x"), EjeSpec("y"))
    }

    /** Los racimos de la muestra (el que atraviesa, en rojo; los demás, de colores; los huecos, en blanco). */
    fun racimos(p: Percolacion): PlotScene {
        val l = p.lado
        val colores = IntArray(l * l) { q ->
            // la fila 0 de u es la de arriba: se pinta arriba invirtiendo las filas de la rejilla
            val i = l - 1 - q / l
            val e = p.etiquetas[i * l + q % l]
            when { e == 0 -> VACIO; e == p.etiquetaQueAtraviesa -> ROJO; else -> Graficos2D.color(e % 7 + 1) }
        }
        return PlotScene(listOf(Rejilla(0.0, l.toDouble(), 0.0, l.toDouble(), l, l, colores)), EjeSpec("", min = 0.0, max = l.toDouble()), EjeSpec("", min = 0.0, max = l.toDouble()))
    }

    /** P(atravesar) frente a p con el umbral medido y el de la red infinita (0,592746). */
    fun atravesar(p: Percolacion): PlotScene? {
        if (p.pBarrido.isEmpty()) return null
        val prim = arrayListOf<Primitiva>(LineaVertical(0.5927460507921, GRIS, 1f))
        p.umbral?.let { prim.add(LineaVertical(it, ROJO, 1f)) }
        prim.add(Polilinea(p.pBarrido, p.pAtraviesa, Graficos2D.color(0), 2f))
        prim.add(Puntos(p.pBarrido, p.pAtraviesa, Graficos2D.color(0), 3.5f))
        return PlotScene(prim, EjeSpec("p"), EjeSpec("P(atravesar)", min = 0.0, max = 1.0))
    }
}
