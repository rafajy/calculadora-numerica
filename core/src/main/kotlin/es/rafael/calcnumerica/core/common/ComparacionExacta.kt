package es.rafael.calcnumerica.core.common

import java.lang.Math
import kotlin.math.abs
import kotlin.math.max

/**
 * Fase 19B: compara un resultado con su valor exacto conocido, para ver si el error estimado del método es honesto.
 *
 * El **error real** es ‖aproximado − exacto‖∞ (para un número, |aproximado − exacto|) y el relativo, ese error dividido por ‖exacto‖∞ (sin relativo si
 * el exacto es 0). Se compara con la salida del resultado que tenga la forma del exacto: la primera escalar si el exacto es un número, el primer vector
 * de su longitud si es un vector, la primera matriz de sus dimensiones si es una matriz (así, en la optimización, `[1, 1]` se compara con x del mínimo
 * y `0` con f(mínimo)). Un vector de un elemento vale como número.
 *
 * El **estimado** es el absoluto del método o, si solo da el relativo, ese relativo por ‖exacto‖∞. El veredicto (Higham, *Accuracy and Stability of
 * Numerical Algorithms*, 2002, §1.2: un error estimado sirve si acota el real) es:
 * - [Veredicto.HONESTA] si el real no pasa del estimado, o si es del orden del redondeo del propio exacto (8 ulp de ‖exacto‖∞: por debajo no hay nada
 *   que medir en doble precisión);
 * - [Veredicto.CERCANA] si lo pasa, pero menos del doble;
 * - [Veredicto.OPTIMISTA] si lo pasa claramente (más del doble): el método promete más de lo que da, que es lo que interesa enseñar.
 */
object ComparacionExacta {
    enum class Veredicto { HONESTA, CERCANA, OPTIMISTA }

    sealed interface Comparacion

    /**
     * La comparación con la salida [salida]: [absoluto] y [relativo] son el error real; [estimado], el absoluto del método (`null` si no lo da);
     * [cociente] = real / estimado (`null` sin estimado o si es 0); [veredicto], `null` sin estimado.
     */
    data class Comparada(
        val salida: String,
        val absoluto: Double,
        val relativo: Double?,
        val estimado: Double?,
        val cociente: Double?,
        val veredicto: Veredicto?,
    ) : Comparacion

    /** El exacto no se puede comparar con ninguna salida: [mensaje] dice por qué. */
    data class NoComparable(val mensaje: String) : Comparacion

    /** Por encima de este cociente real / estimado, la estimación es optimista. */
    const val COCIENTE_OPTIMISTA = 2.0

    fun comparar(salidas: List<Salida>, exacto: Valor, estimado: ErrorEstimado?): Comparacion {
        val e = componentes(exacto) ?: return NoComparable(
            "el valor exacto debe ser un número, un vector o una matriz reales, y es ${descripcion(exacto)}",
        )
        if (e.datos.any { !it.isFinite() }) return NoComparable("el valor exacto debe ser finito")
        val elegida = salidas.firstOrNull { s -> componentes(s.valor)?.let { mismaForma(it, e) } == true }
            ?: return NoComparable("el valor exacto es ${descripcion(exacto)} y ninguna salida tiene esa forma (${salidas.joinToString(", ") { "${it.nombre}: ${descripcion(it.valor)}" }})")
        val a = componentes(elegida.valor)!!.datos
        var real = 0.0
        var norma = 0.0
        for (i in a.indices) {
            real = max(real, abs(a[i] - e.datos[i]))
            norma = max(norma, abs(e.datos[i]))
        }
        if (!real.isFinite()) return NoComparable("la salida «${elegida.nombre}» no es finita")
        val relativo = if (norma > 0) real / norma else null
        val est = estimado?.let { it.absoluto ?: it.relativo?.times(norma) }
        val suelo = 8 * Math.ulp(norma)
        val veredicto = est?.let {
            when {
                real <= it || real <= suelo -> Veredicto.HONESTA
                real <= COCIENTE_OPTIMISTA * it -> Veredicto.CERCANA
                else -> Veredicto.OPTIMISTA
            }
        }
        val cociente = est?.takeIf { it > 0 }?.let { real / it }
        return Comparada(elegida.nombre, real, relativo, est, cociente, veredicto)
    }

    /** Los números de un valor con su forma (filas × columnas; un número o un vector de 1 es 1 × 1, un vector de n es n × 1). */
    private class Componentes(val filas: Int, val columnas: Int, val datos: DoubleArray)

    private fun componentes(v: Valor): Componentes? = when (v) {
        is Valor.Escalar -> Componentes(1, 1, doubleArrayOf(v.valor))
        is Valor.Vector -> Componentes(v.tamano, 1, v.aArray())
        is Valor.Matriz -> if (v.columnas == 1) Componentes(v.filas, 1, v.aArray()) else Componentes(v.filas, v.columnas, v.aArray())
        else -> null
    }

    private fun mismaForma(a: Componentes, b: Componentes) = a.filas == b.filas && a.columnas == b.columnas

    private fun descripcion(v: Valor): String = when (v) {
        is Valor.Escalar -> "un número"
        is Valor.Vector -> if (v.tamano == 1) "un número" else "un vector de ${v.tamano}"
        is Valor.Matriz -> if (v.columnas == 1) "un vector de ${v.filas}" else "una matriz ${v.filas}×${v.columnas}"
        is Valor.Complejo, is Valor.VectorComplejo -> "complejo"
        else -> "otro tipo de dato"
    }
}
