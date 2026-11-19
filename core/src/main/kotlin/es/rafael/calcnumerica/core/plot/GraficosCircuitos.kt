package es.rafael.calcnumerica.core.plot

import es.rafael.calcnumerica.core.physics.DiagramaBode
import es.rafael.calcnumerica.core.physics.SolucionTransitoria

/**
 * Diagrama de Bode reutilizable (fase 24A; lo usarán también los filtros de la PM11): magnitud en dB y fase en grados frente a la frecuencia en
 * escala logarítmica, con el pico marcado y las frecuencias de corte como verticales discontinuas.
 */
object GraficosBode {
    fun magnitud(f: DoubleArray, db: DoubleArray, pico: Pair<Double, Double>? = null, cortes: List<Double> = emptyList(), etiquetaY: String = "|H| (dB)"): PlotScene {
        val prim = ArrayList<Primitiva>()
        for (c in cortes) prim.add(LineaVertical(c, Graficos2D.color(2), 1f, discontinua = true))
        prim.add(Polilinea(f, db, Graficos2D.color(0), 2f))
        pico?.let { prim.add(Puntos(doubleArrayOf(it.first), doubleArrayOf(it.second), Graficos2D.color(1), 4.5f)) }
        return PlotScene(prim, EjeSpec("f (Hz)", TipoEscala.LOGARITMICA), EjeSpec(etiquetaY))
    }

    fun fase(f: DoubleArray, fase: DoubleArray, cortes: List<Double> = emptyList()): PlotScene {
        val prim = ArrayList<Primitiva>()
        for (c in cortes) prim.add(LineaVertical(c, Graficos2D.color(2), 1f, discontinua = true))
        prim.add(Polilinea(f, fase, Graficos2D.color(3), 2f))
        return PlotScene(prim, EjeSpec("f (Hz)", TipoEscala.LOGARITMICA), EjeSpec("fase (°)"))
    }

    fun de(b: DiagramaBode): Pair<PlotScene, PlotScene> =
        magnitud(b.frecuencias, b.magnitudDb, b.pico?.let { it.frecuencia to it.db }, b.cortes) to fase(b.frecuencias, b.fase, b.cortes)
}

/** Gráficas del transitorio de un circuito: tensiones de nodo, corrientes y el balance de energía. */
object GraficosCircuitos {
    const val MAX_CURVAS = 6

    /** Las tensiones de los primeros nodos (o de los [nodos] pedidos) frente a t. */
    fun tensiones(s: SolucionTransitoria, nodos: List<String> = s.circuito.nodos): PlotScene? {
        if (s.t.size < 2) return null
        val prim = nodos.take(MAX_CURVAS).mapIndexedNotNull { j, n ->
            if (s.tension(n, 0) == null) null else Polilinea(s.t, DoubleArray(s.t.size) { s.tension(n, it)!! }, Graficos2D.color(j), 1.8f)
        }
        return if (prim.isEmpty()) null else PlotScene(prim, EjeSpec("t (s)"), EjeSpec("V"))
    }

    /** Las corrientes de los primeros elementos (o de los [elementos] pedidos) frente a t. */
    fun corrientes(s: SolucionTransitoria, elementos: List<String> = s.circuito.elementos.map { it.nombre }): PlotScene? {
        if (s.t.size < 2) return null
        val prim = elementos.take(MAX_CURVAS).mapIndexedNotNull { j, n ->
            if (s.corriente(n, 0) == null) null else Polilinea(s.t, DoubleArray(s.t.size) { s.corriente(n, it)!! }, Graficos2D.color(j), 1.8f)
        }
        return if (prim.isEmpty()) null else PlotScene(prim, EjeSpec("t (s)"), EjeSpec("A"))
    }

    /** W de las fuentes, W disipada, ΔE almacenada y W_R + ΔE (discontinua, que debe coincidir con la primera). */
    fun energia(s: SolucionTransitoria): PlotScene? {
        if (s.t.size < 2) return null
        val e0 = s.energiaAlmacenada[0]
        val delta = DoubleArray(s.t.size) { s.energiaAlmacenada[it] - e0 }
        val suma = DoubleArray(s.t.size) { s.energiaDisipada[it] + delta[it] }
        return PlotScene(
            listOf(
                Polilinea(s.t, s.energiaFuentes, Graficos2D.color(0), 2.2f),
                Polilinea(s.t, s.energiaDisipada, Graficos2D.color(1), 1.6f),
                Polilinea(s.t, delta, Graficos2D.color(2), 1.6f),
                Polilinea(s.t, suma, Graficos2D.color(3), 1.4f, discontinua = true),
            ),
            EjeSpec("t (s)"), EjeSpec("J"),
        )
    }
}
