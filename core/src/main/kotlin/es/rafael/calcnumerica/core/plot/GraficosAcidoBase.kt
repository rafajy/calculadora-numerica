package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.chem.EspeciacionAB
import es.rafael.calcnumerica.core.chem.ValoracionAB

/** Gráficas del equilibrio ácido-base (fase 26F). */
object GraficosAcidoBase {
    private const val GRIS = 0xFF757575.toInt()
    private const val ROJO = 0xFFC62828.toInt()

    /** Las fracciones de cada especie frente al pH (0 a 14), con el pH de la disolución marcado si se da; el nombre de cada curva en su máximo. */
    fun especiacion(e: EspeciacionAB, ph: Double?): PlotScene {
        val prim = ArrayList<Primitiva>()
        if (ph != null) prim.add(LineaVertical(ph, GRIS, 1f))
        for ((j, f) in e.fracciones.withIndex()) {
            prim.add(Polilinea(e.ph, f, Graficos2D.color(j), 2f))
            val k = f.indices.maxBy { f[it] }
            prim.add(Texto(e.ph[k], minOf(f[k] + 0.04, 1.04), e.nombres[j], Graficos2D.color(j), 11f, Alineacion.CENTRO))
        }
        return PlotScene(prim, EjeSpec("pH", min = 0.0, max = 14.0), EjeSpec("fracción", min = 0.0, max = 1.1))
    }

    /** La curva de valoración pH(V) con las equivalencias. */
    fun curva(v: ValoracionAB): PlotScene {
        val prim = ArrayList<Primitiva>()
        for (e in v.equivalencias) prim.add(LineaVertical(e.volumen, GRIS, 1f))
        prim.add(Polilinea(v.volumenes, v.ph, Graficos2D.color(0), 2f))
        if (v.equivalencias.isNotEmpty()) prim.add(Puntos(DoubleArray(v.equivalencias.size) { v.equivalencias[it].volumen }, DoubleArray(v.equivalencias.size) { v.equivalencias[it].ph }, ROJO, 5f))
        return PlotScene(prim, EjeSpec("V añadido"), EjeSpec("pH"))
    }

    /** |dpH/dV| frente al volumen (escala logarítmica: los saltos son picos). */
    fun derivada(v: ValoracionAB): PlotScene {
        val d = v.derivada
        val y = DoubleArray(d.size) { kotlin.math.abs(d[it]) }
        val prim = ArrayList<Primitiva>()
        for (e in v.equivalencias) prim.add(LineaVertical(e.volumen, GRIS, 1f))
        prim.add(Polilinea(v.volumenes, y, Graficos2D.color(1), 2f))
        return PlotScene(prim, EjeSpec("V añadido"), EjeSpec("|dpH/dV|", TipoEscala.LOGARITMICA))
    }
}
