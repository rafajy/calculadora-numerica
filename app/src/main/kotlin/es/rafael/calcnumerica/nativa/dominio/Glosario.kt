package es.rafael.calcnumerica.nativa.dominio

import androidx.annotation.StringRes
import es.rafael.calcnumerica.nativa.R
import java.text.Normalizer

/**
 * Fase 30A (usabilidad, decisión 10): el glosario de términos técnicos. En los textos de la app (la interpretación, el veredicto, la tarea de un
 * módulo…) cada término se marca y, al tocarlo, se lee su explicación (dos líneas y un ejemplo). El término técnico no se quita: se explica.
 */
object Glosario {
    /** Un término, con su [titulo] y su explicación ([def]) en `strings.xml` (`<clave>_titulo`, `<clave>_def`) y las formas que lo nombran. */
    enum class Termino(val clave: String, @StringRes val titulo: Int, @StringRes val def: Int, vararg val formas: String) {
        ORDEN("glo_orden", R.string.glo_orden_titulo, R.string.glo_orden_def, "orden de convergencia"),
        ERROR_ESTIMADO("glo_error_estimado", R.string.glo_error_estimado_titulo, R.string.glo_error_estimado_def, "error estimado"),
        CIFRAS("glo_cifras", R.string.glo_cifras_titulo, R.string.glo_cifras_def, "cifras correctas", "cifras significativas"),
        CAMBIO_SIGNO("glo_cambio_signo", R.string.glo_cambio_signo_titulo, R.string.glo_cambio_signo_def, "cambio de signo", "cambios de signo"),
        RESIDUO("glo_residuo", R.string.glo_residuo_titulo, R.string.glo_residuo_def, "residuo", "residuos"),
        TOLERANCIA("glo_tolerancia", R.string.glo_tolerancia_titulo, R.string.glo_tolerancia_def, "tolerancia", "tolerancias"),
        ITERACION("glo_iteracion", R.string.glo_iteracion_titulo, R.string.glo_iteracion_def, "iteración", "iteraciones"),
        CONVERGENCIA("glo_convergencia", R.string.glo_convergencia_titulo, R.string.glo_convergencia_def, "convergencia", "converge", "convergen"),
        INTERVALO("glo_intervalo", R.string.glo_intervalo_titulo, R.string.glo_intervalo_def, "intervalo"),
        RAIZ("glo_raiz", R.string.glo_raiz_titulo, R.string.glo_raiz_def, "raíz", "raíces"),
        MULTIPLICIDAD("glo_multiplicidad", R.string.glo_multiplicidad_titulo, R.string.glo_multiplicidad_def, "multiplicidad", "raíz triple", "raíz doble"),
        POLO("glo_polo", R.string.glo_polo_titulo, R.string.glo_polo_def, "polo", "polos"),
        // fase 30C: los términos de los métodos (la línea de métodos de cada módulo y sus resultados)
        JACOBIANO("glo_jacobiano", R.string.glo_jacobiano_titulo, R.string.glo_jacobiano_def, "jacobiano", "jacobiana", "matriz jacobiana"),
        HESSIANA("glo_hessiana", R.string.glo_hessiana_titulo, R.string.glo_hessiana_def, "hessiana", "hessiano"),
        AUTOVALOR("glo_autovalor", R.string.glo_autovalor_titulo, R.string.glo_autovalor_def, "autovalor", "autovalores", "valor propio", "valores propios"),
        CONDICIONAMIENTO("glo_condicionamiento", R.string.glo_condicionamiento_titulo, R.string.glo_condicionamiento_def, "condicionamiento", "número de condición", "mal condicionada", "mal condicionado"),
        RIGIDEZ("glo_rigidez", R.string.glo_rigidez_titulo, R.string.glo_rigidez_def, "rigidez", "rígida", "rígidas"),
        INTERPOLACION("glo_interpolacion", R.string.glo_interpolacion_titulo, R.string.glo_interpolacion_def, "interpolación", "interpolar", "interpola"),
        SPLINE("glo_spline", R.string.glo_spline_titulo, R.string.glo_spline_def, "spline", "splines"),
        MINIMOS_CUADRADOS("glo_minimos_cuadrados", R.string.glo_minimos_cuadrados_titulo, R.string.glo_minimos_cuadrados_def, "mínimos cuadrados"),
        DIFERENCIAS_FINITAS("glo_diferencias_finitas", R.string.glo_diferencias_finitas_titulo, R.string.glo_diferencias_finitas_def, "diferencias finitas"),
        CUADRATURA("glo_cuadratura", R.string.glo_cuadratura_titulo, R.string.glo_cuadratura_def, "cuadratura", "cuadraturas"),
        RICHARDSON("glo_richardson", R.string.glo_richardson_titulo, R.string.glo_richardson_def, "extrapolación de Richardson", "Richardson"),
        MALLA("glo_malla", R.string.glo_malla_titulo, R.string.glo_malla_def, "malla", "mallas"),
        ESTABILIDAD("glo_estabilidad", R.string.glo_estabilidad_titulo, R.string.glo_estabilidad_def, "estabilidad", "inestable", "inestables"),
    }

    /** Un término encontrado en un texto: de [inicio] a [fin] (sin incluir). */
    data class Hallazgo(val inicio: Int, val fin: Int, val termino: Termino)

    /** Todas las formas, de la más larga a la más corta (así gana «orden de convergencia» a «convergencia»), ya sin tildes ni mayúsculas. */
    private val formas: List<Pair<String, Termino>> =
        Termino.entries.flatMap { t -> t.formas.map { plano(it) to t } }.sortedByDescending { it.first.length }

    /**
     * Los términos de [texto], en orden, como palabras enteras y sin importar mayúsculas ni tildes; cada término, una sola vez (la primera) para
     * no llenar el texto de subrayados.
     */
    fun buscar(texto: String): List<Hallazgo> {
        val p = plano(texto)
        val ocupado = BooleanArray(p.length)
        val vistos = HashSet<Termino>()
        val hallazgos = ArrayList<Hallazgo>()
        for ((forma, termino) in formas) {
            if (termino in vistos) continue
            var desde = 0
            while (true) {
                val i = p.indexOf(forma, desde)
                if (i < 0) break
                val fin = i + forma.length
                val libre = (i until fin).none { ocupado[it] }
                if (libre && !letra(p, i - 1) && !letra(p, fin)) {
                    for (k in i until fin) ocupado[k] = true
                    hallazgos.add(Hallazgo(i, fin, termino))
                    vistos.add(termino)
                    break
                }
                desde = i + 1
            }
        }
        return hallazgos.sortedBy { it.inicio }
    }

    private fun letra(s: String, i: Int) = i in s.indices && s[i].isLetter()

    /** Sin tildes y en minúsculas, con la MISMA longitud que el original (así las posiciones valen para el texto de verdad). */
    private fun plano(s: String): String = buildString(s.length) {
        for (c in s) {
            val sin = Normalizer.normalize(c.toString(), Normalizer.Form.NFD).firstOrNull() ?: c
            append(sin.lowercaseChar())
        }
    }
}
