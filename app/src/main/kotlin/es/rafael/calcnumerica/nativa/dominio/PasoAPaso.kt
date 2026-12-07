package es.rafael.calcnumerica.nativa.dominio

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Traza
import es.rafael.calcnumerica.core.plot.EjeSpec
import es.rafael.calcnumerica.core.plot.GraficosRaiz
import es.rafael.calcnumerica.core.plot.LineaVertical
import es.rafael.calcnumerica.core.plot.PlotScene
import es.rafael.calcnumerica.core.plot.Polilinea
import es.rafael.calcnumerica.core.plot.Puntos
import es.rafael.calcnumerica.core.plot.TipoEscala
import es.rafael.calcnumerica.nativa.ui.componentes.cifras

/** Un paso: su [numero] (desde 1), los [valores] de cada columna de la tabla y, si la ficha tiene plantilla, su [explicacion]. */
class Paso(val numero: Int, val valores: List<Pair<String, String>>, val explicacion: String?)

/**
 * El paso a paso de un método (SPEC §15) sobre su tabla de iteraciones ([Traza]): cada fila es un paso con sus valores (10 cifras, como en la
 * tabla) y, si la ficha trae una [plantilla], la frase del paso con `{columna}` sustituido por el valor de esa fila (p. ej. «x = {xₖ}, f(x) =
 * {f(xₖ)}»). `{columna}` de una columna que no existe se deja tal cual; [columnasDesconocidas] lo detecta (lo comprueban las pruebas).
 */
class PasoAPaso(val traza: Traza, val plantilla: String?) {
    val total: Int get() = traza.filas.size

    fun paso(indice: Int): Paso {
        val fila = traza.filas[indice]
        val valores = traza.columnas.mapIndexed { j, c -> c to (fila.getOrNull(j)?.cifras() ?: "—") }
        val texto = plantilla?.let { p -> REGEX.replace(p) { m -> valores.firstOrNull { it.first == m.groupValues[1] }?.second ?: m.value } }
        return Paso(indice + 1, valores, texto)
    }

    /**
     * Fase 30F: la columna que dice cómo avanza el método, para su gráfica: la primera (tras la del número de paso) que mide cuánto falta (una
     * norma ‖·‖, |Δx|, la diferencia, el error, el cambio, la violación o el tamaño del símplice); si no hay ninguna, el valor que va calculando
     * (la segunda columna).
     */
    val columnaProgreso: Int by lazy {
        traza.columnas.indices.drop(1).firstOrNull { j -> PROGRESO.containsMatchIn(traza.columnas[j]) } ?: if (traza.columnas.size > 1) 1 else 0
    }

    private fun valor(i: Int): Double = traza.filas[i].getOrNull(columnaProgreso) ?: Double.NaN

    /** ¿Va en escala logarítmica? Sí si todos sus valores finitos son positivos (los errores y residuos bajan órdenes de magnitud). */
    val logaritmica: Boolean by lazy {
        val v = traza.filas.indices.map { valor(it) }.filter { it.isFinite() }
        v.size >= 2 && v.all { it > 0 } && v.max() / v.min() >= 100
    }

    /**
     * Fase 30F: la gráfica del paso [indice]: la columna de progreso en todos los pasos (1, 2, …) y, en naranja, el paso actual con su línea
     * vertical. Los valores no finitos se quedan fuera (cortan la línea).
     */
    fun escena(indice: Int): PlotScene {
        val xs = DoubleArray(total) { (it + 1).toDouble() }
        val ys = DoubleArray(total) { valor(it).let { v -> if (v.isFinite() && (!logaritmica || v > 0)) v else Double.NaN } }
        val actual = ys[indice]
        val prims = buildList {
            add(Polilinea(xs, ys, GraficosRaiz.COLOR_CURVA, 2f))
            add(Puntos(xs.filterIndexed { i, _ -> ys[i].isFinite() }.toDoubleArray(), ys.filter { it.isFinite() }.toDoubleArray(), GraficosRaiz.COLOR_CURVA, 2.5f))
            add(LineaVertical(indice + 1.0, GraficosRaiz.COLOR_MARCA, 1.5f, true))
            if (actual.isFinite()) add(Puntos(doubleArrayOf(indice + 1.0), doubleArrayOf(actual), GraficosRaiz.COLOR_MARCA, 5f))
        }
        return PlotScene(prims, EjeSpec("paso"), EjeSpec(traza.columnas[columnaProgreso], if (logaritmica) TipoEscala.LOGARITMICA else TipoEscala.LINEAL))
    }

    companion object {
        private val REGEX = Regex("\\{([^{}]+)\\}")

        /** Los nombres de columna que miden cuánto le falta al método (ver [columnaProgreso]). */
        private val PROGRESO = Regex("‖|\\|Δ|^Δ|diferencia|error|cambio|violación|tamaño", RegexOption.IGNORE_CASE)

        /** Las `{columna}` de [plantilla] que no son columnas de la tabla. */
        fun columnasDesconocidas(plantilla: String, columnas: List<String>): List<String> =
            REGEX.findAll(plantilla).map { it.groupValues[1] }.filter { it !in columnas }.toList()
    }
}
