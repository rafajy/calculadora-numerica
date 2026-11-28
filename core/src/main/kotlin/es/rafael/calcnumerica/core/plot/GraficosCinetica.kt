package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.reactions.AjusteCinetica
import es.rafael.calcnumerica.core.reactions.ComparacionEstocastica
import es.rafael.calcnumerica.core.reactions.SimulacionCinetica

/** Gráficas de la cinética química (fase 26O). */
object GraficosCinetica {
    /** El tiempo en escala logarítmica no admite el 0: se corta. */
    private fun eje(t: DoubleArray, log: Boolean) = if (log) DoubleArray(t.size) { if (t[it] > 0) t[it] else Double.NaN } else t

    /** Las concentraciones frente al tiempo (con [logT], en escala logarítmica de t; con [logC], de C). */
    fun concentraciones(s: SimulacionCinetica, logT: Boolean, logC: Boolean = false): PlotScene {
        val x = eje(s.t, logT)
        val prim = s.especies.indices.map { j ->
            Polilinea(x, DoubleArray(s.t.size) { k -> s.y[k][j].let { v -> if (logC && v <= 0) Double.NaN else v } }, Graficos2D.color(j), 2f)
        } + s.especies.indices.map { j ->
            val k = s.t.indices.maxBy { s.y[it][j] }
            Texto(x[k].takeIf { it.isFinite() } ?: s.t.last(), s.y[k][j], s.especies[j], Graficos2D.color(j), 11f, Alineacion.IZQUIERDA)
        }
        return PlotScene(prim, EjeSpec("t", if (logT) TipoEscala.LOGARITMICA else TipoEscala.LINEAL), EjeSpec("concentración", if (logC) TipoEscala.LOGARITMICA else TipoEscala.LINEAL))
    }

    /** El mecanismo completo (continuo) y la aproximación de estado estacionario (discontinua) de cada especie. */
    fun estacionario(s: SimulacionCinetica, logT: Boolean): PlotScene? {
        val a = s.aproximacion ?: return null
        val x = eje(s.t, logT)
        val prim = ArrayList<Primitiva>()
        for (j in s.especies.indices) {
            prim.add(Polilinea(x, DoubleArray(s.t.size) { s.y[it][j] }, Graficos2D.color(j), 2f))
            prim.add(Polilinea(eje(a.t, logT), DoubleArray(a.t.size) { a.y[it][j] }, Graficos2D.color(j), 1.5f, discontinua = true))
        }
        return PlotScene(prim, EjeSpec("t", if (logT) TipoEscala.LOGARITMICA else TipoEscala.LINEAL), EjeSpec("concentración"))
    }

    /** Las medidas (puntos) y las curvas ajustadas de cada especie observada (en una rejilla fina: [curvas] = (t, y por especie)). */
    fun ajuste(a: AjusteCinetica, tFino: DoubleArray, curvas: List<DoubleArray>): PlotScene {
        val prim = ArrayList<Primitiva>()
        for (j in a.observadas.indices) {
            prim.add(Polilinea(tFino, curvas[j], Graficos2D.color(j), 2f))
            prim.add(Puntos(a.t, DoubleArray(a.t.size) { a.datos[it][j] }, Graficos2D.color(j), 4f))
        }
        return PlotScene(prim, EjeSpec("t"), EjeSpec("concentración"))
    }

    /** La media estocástica (continua), sus bandas del 5 al 95 % (finas) y la determinista (discontinua) de cada especie. */
    fun estocastico(c: ComparacionEstocastica): PlotScene {
        val e = c.ensayo
        val prim = ArrayList<Primitiva>()
        for (j in e.especies.indices) {
            prim.add(Polilinea(e.t, DoubleArray(e.t.size) { e.p05[it][j] }, Graficos2D.color(j), 0.8f))
            prim.add(Polilinea(e.t, DoubleArray(e.t.size) { e.p95[it][j] }, Graficos2D.color(j), 0.8f))
            prim.add(Polilinea(e.t, DoubleArray(e.t.size) { e.media[it][j] }, Graficos2D.color(j), 2f))
            prim.add(Polilinea(e.t, DoubleArray(e.t.size) { c.determinista[it][j] }, Graficos2D.color(j), 1.5f, discontinua = true))
        }
        return PlotScene(prim, EjeSpec("t"), EjeSpec("moléculas", min = 0.0))
    }

    /** Las primeras trayectorias estocásticas de la especie [j]. */
    fun trayectorias(c: ComparacionEstocastica, j: Int): PlotScene {
        val e = c.ensayo
        val prim = e.trayectorias.mapIndexed { k, tr -> Polilinea(e.t, DoubleArray(e.t.size) { tr[it][j] }, Graficos2D.color(k), 1.2f) } +
            Polilinea(e.t, DoubleArray(e.t.size) { c.determinista[it][j] }, 0xFF424242.toInt(), 1.5f, discontinua = true)
        return PlotScene(prim, EjeSpec("t"), EjeSpec("${e.especies[j]} (moléculas)", min = 0.0))
    }
}
