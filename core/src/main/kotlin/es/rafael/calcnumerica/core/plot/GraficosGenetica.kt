package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.bio.ContrasteHardyWeinberg
import es.rafael.calcnumerica.core.bio.SeleccionGenetica
import es.rafael.calcnumerica.core.bio.WrightFisher
import kotlin.math.max

/** Gráficas de la genética de poblaciones (fase 26G). */
object GraficosGenetica {
    private const val VERDE = 0xFF2E7D32.toInt()
    private const val ROJO = 0xFFC62828.toInt()

    /** Observados (barras) y esperados por Hardy–Weinberg (puntos) para AA, Aa, aa. */
    fun hardyWeinberg(c: ContrasteHardyWeinberg): PlotScene {
        val prim = ArrayList<Primitiva>()
        for (i in 0..2) {
            val x0 = i - 0.3
            val x1 = i + 0.3
            prim.add(Relleno(doubleArrayOf(x0, x1, x1, x0), doubleArrayOf(0.0, 0.0, c.observados[i], c.observados[i]), Graficos2D.color(0)))
        }
        prim.add(Puntos(doubleArrayOf(0.0, 1.0, 2.0), c.esperados, ROJO, 6f))
        prim.add(Texto(0.0, 0.0, "AA", Graficos2D.COLOR_EJES, 11f, Alineacion.CENTRO))
        prim.add(Texto(1.0, 0.0, "Aa", Graficos2D.COLOR_EJES, 11f, Alineacion.CENTRO))
        prim.add(Texto(2.0, 0.0, "aa", Graficos2D.COLOR_EJES, 11f, Alineacion.CENTRO))
        val alto = max(c.observados.max(), c.esperados.max()) * 1.1
        return PlotScene(prim, EjeSpec("genotipo", min = -0.6, max = 2.6), EjeSpec("individuos", min = 0.0, max = alto))
    }

    /** p(t) con los equilibrios (verde: estable; rojo: inestable). */
    fun seleccion(s: SeleccionGenetica): PlotScene {
        val t = DoubleArray(s.p.size) { it.toDouble() }
        val prim = ArrayList<Primitiva>()
        for (e in s.equilibrios) prim.add(LineaHorizontal(e.p, if (e.estable) VERDE else ROJO, 1f))
        prim.add(Polilinea(t, s.p, Graficos2D.color(0), 2f))
        return PlotScene(prim, EjeSpec("generación"), EjeSpec("p", min = 0.0, max = 1.0))
    }

    /** Las trayectorias de las primeras réplicas. */
    fun trayectorias(w: WrightFisher): PlotScene {
        val t = DoubleArray(w.generaciones + 1) { it.toDouble() }
        // se recorta el eje de tiempo a la última absorción visible (con margen)
        var fin = 1
        for (tr in w.trayectorias) {
            val ultimo = (tr.indices.reversed().firstOrNull { it > 0 && tr[it] != tr[it - 1] } ?: 0) + 1
            fin = max(fin, ultimo)
        }
        fin = (fin * 1.1).toInt().coerceIn(1, w.generaciones)
        val prim = w.trayectorias.mapIndexed { i, tr -> Polilinea(t.copyOf(fin + 1), tr.copyOf(fin + 1), Graficos2D.color(i), 1.4f) }
        return PlotScene(prim, EjeSpec("generación"), EjeSpec("p", min = 0.0, max = 1.0))
    }

    /** El histograma de los tiempos de absorción (fijación o pérdida); null si no hubo absorciones. */
    fun tiempos(w: WrightFisher): PlotScene? {
        if (w.tiempos.isEmpty()) return null
        val maximo = w.tiempos.max().coerceAtLeast(1)
        val clases = minOf(40, maximo)
        val ancho = maximo.toDouble() / clases
        val cuenta = IntArray(clases)
        for (x in w.tiempos) cuenta[minOf(clases - 1, (x / ancho).toInt())]++
        val prim = ArrayList<Primitiva>()
        for (k in 0 until clases) {
            val a = k * ancho
            val b = a + ancho
            prim.add(Relleno(doubleArrayOf(a, b, b, a), doubleArrayOf(0.0, 0.0, cuenta[k].toDouble(), cuenta[k].toDouble()), Graficos2D.color(2)))
        }
        return PlotScene(prim, EjeSpec("generaciones hasta la absorción", min = 0.0, max = maximo.toDouble()), EjeSpec("réplicas", min = 0.0))
    }
}
