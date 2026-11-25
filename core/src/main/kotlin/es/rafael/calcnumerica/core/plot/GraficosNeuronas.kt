package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.bio.CurvaFI
import es.rafael.calcnumerica.core.bio.ModeloNeurona
import es.rafael.calcnumerica.core.bio.Neuronas
import es.rafael.calcnumerica.core.bio.SimulacionNeurona

/** Gráficas de las neuronas excitables (fase 26H). */
object GraficosNeuronas {
    private const val ROJO = 0xFFC62828.toInt()

    /** V(t) (o v(t)) con los disparos marcados. */
    fun voltaje(s: SimulacionNeurona): PlotScene {
        val prim = ArrayList<Primitiva>()
        prim.add(Polilinea(s.t, s.v, Graficos2D.color(0), 1.8f))
        val umbral = if (s.modelo == ModeloNeurona.HODGKIN_HUXLEY) 0.0 else 1.0
        if (s.disparos.isNotEmpty()) prim.add(Puntos(s.disparos, DoubleArray(s.disparos.size) { umbral }, ROJO, 3.5f))
        return PlotScene(prim, EjeSpec(if (s.modelo == ModeloNeurona.HODGKIN_HUXLEY) "t (ms)" else "t"), EjeSpec(if (s.modelo == ModeloNeurona.HODGKIN_HUXLEY) "V (mV)" else "v"))
    }

    /** Las compuertas m, h, n (HH) o la recuperación w (FHN) frente al tiempo. */
    fun compuertas(s: SimulacionNeurona): PlotScene =
        PlotScene((1 until s.estados.size).map { Polilinea(s.t, s.estados[it], Graficos2D.color(it), 1.6f) }, EjeSpec("t"), EjeSpec(s.nombres.drop(1).joinToString(", ")))

    /** El plano de fases: en FHN (v, w) con las dos nulclinas; en HH, la proyección (V, n). */
    fun fases(s: SimulacionNeurona): PlotScene {
        val prim = ArrayList<Primitiva>()
        val iy = if (s.modelo == ModeloNeurona.HODGKIN_HUXLEY) 3 else 1
        if (s.modelo == ModeloNeurona.FITZHUGH_NAGUMO) {
            val vs = DoubleArray(201) { -2.5 + 5.0 * it / 200 }
            prim.add(Polilinea(vs, DoubleArray(vs.size) { vs[it] - vs[it] * vs[it] * vs[it] / 3 + s.corriente }, Graficos2D.COLOR_EJES, 1.2f, discontinua = true))
            prim.add(Polilinea(vs, DoubleArray(vs.size) { (vs[it] + Neuronas.A_FHN) / Neuronas.B_FHN }, Graficos2D.COLOR_EJES, 1.2f, discontinua = true))
        }
        prim.add(Polilinea(s.v, s.estados[iy], Graficos2D.color(0), 1.6f))
        s.reposo?.let { prim.add(Puntos(doubleArrayOf(it[0]), doubleArrayOf(it[iy]), if (s.reposoEstable == true) 0xFF2E7D32.toInt() else ROJO, 5f)) }
        return if (s.modelo == ModeloNeurona.FITZHUGH_NAGUMO) PlotScene(prim, EjeSpec("v", min = -2.5, max = 2.5), EjeSpec("w", min = -1.0, max = 2.5))
        else PlotScene(prim, EjeSpec("V (mV)"), EjeSpec("n"))
    }

    /** La curva f–I. */
    fun frecuencias(c: CurvaFI): PlotScene {
        val prim = ArrayList<Primitiva>()
        prim.add(Polilinea(c.corrientes, c.frecuencias, Graficos2D.color(0), 2f))
        prim.add(Puntos(c.corrientes, c.frecuencias, Graficos2D.color(0), 3f))
        c.hopf?.let { prim.add(LineaVertical(it, ROJO, 1.2f)) }
        return PlotScene(prim, EjeSpec("I"), EjeSpec(if (c.modelo == ModeloNeurona.HODGKIN_HUXLEY) "frecuencia (Hz)" else "frecuencia", min = 0.0))
    }

    /** La mayor parte real de los valores propios del equilibrio frente a I, con el cero y el Hopf. */
    fun estabilidad(c: CurvaFI): PlotScene {
        val prim = ArrayList<Primitiva>()
        prim.add(LineaHorizontal(0.0, Graficos2D.COLOR_EJES, 1f, discontinua = false))
        prim.add(Polilinea(c.corrientes, c.parteReal, Graficos2D.color(1), 2f))
        c.hopf?.let { prim.add(LineaVertical(it, ROJO, 1.2f)) }
        return PlotScene(prim, EjeSpec("I"), EjeSpec("máx Re λ"))
    }
}
