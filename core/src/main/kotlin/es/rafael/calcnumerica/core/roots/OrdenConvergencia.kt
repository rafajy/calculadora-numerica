package es.rafael.calcnumerica.core.roots

import es.rafael.calcnumerica.core.common.Traza
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/** Tipo de convergencia que sugiere el orden observado. */
enum class TipoConvergencia { NO_CONVERGE, LINEAL, SUPERLINEAL, CUADRATICA, CUBICA_O_MAS }

/**
 * El orden de convergencia p estimado y la constante asintótica λ de `e_{k+1} ≈ λ·e_kᵖ`; [pares] es cuántos pares de errores
 * consecutivos se usaron. [orden] es `null` si no hay datos suficientes (nunca un NaN).
 */
class OrdenObservado(val orden: Double?, val constante: Double?, val pares: Int) {
    val tipo: TipoConvergencia?
        get() = when {
            orden == null -> null
            orden < 0.9 -> TipoConvergencia.NO_CONVERGE
            orden < 1.15 -> if (constante != null && constante >= 1.0) TipoConvergencia.NO_CONVERGE else TipoConvergencia.LINEAL
            orden < 1.85 -> TipoConvergencia.SUPERLINEAL
            orden < 2.5 -> TipoConvergencia.CUADRATICA
            else -> TipoConvergencia.CUBICA_O_MAS
        }
}

/**
 * **Orden de convergencia observado** (SPEC §4, laboratorio): con los errores `eₖ = |xₖ − r|` de los iterados y la raíz de referencia
 * `r`, de `e_{k+1} ≈ λ·eₖᵖ` sale `ln e_{k+1} = p·ln eₖ + ln λ`, y p es la pendiente del ajuste por mínimos cuadrados de todos los pares
 * útiles. Con una recta de ajuste (en lugar del cociente de tres errores) se amortigua el ruido de los métodos de encierro, cuyo error no
 * es monótono (Burden y Faires, *Numerical Analysis*, §2.4; Gautschi, *Numerical Analysis*, §4.2).
 *
 * La sucesión se corta en el primer iterado que ya está en el ruido de redondeo (≈ 1e-13·max(1, |r|)): lo que viene después (un método de
 * encierro que sigue cerrando el intervalo desde el otro lado, por ejemplo) ya no mide el orden del método. Un par es útil si ambos errores
 * están por encima de ese ruido, son finitos y el error cambia de verdad (los pares «sin progreso» se descartan); con menos de dos pares
 * no hay estimación.
 */
object OrdenConvergencia {
    private const val RUIDO = 1e-13
    private const val MAX_PARES = 60
    private const val SIN_PROGRESO = 0.01

    fun estimar(iterados: DoubleArray, raiz: Double): OrdenObservado {
        if (!raiz.isFinite()) return OrdenObservado(null, null, 0)
        val piso = RUIDO * max(1.0, abs(raiz))
        val e = DoubleArray(iterados.size) { abs(iterados[it] - raiz) }
        val xs = ArrayList<Double>()
        val ys = ArrayList<Double>()
        for (k in 0 until e.size - 1) {
            val a = e[k]
            val b = e[k + 1]
            if (a <= piso) break // ya en el ruido: el resto no mide el método
            if (!a.isFinite() || !b.isFinite() || b <= piso || abs(ln(b / a)) < SIN_PROGRESO) continue
            xs.add(ln(a))
            ys.add(ln(b))
        }
        val usados = if (xs.size > MAX_PARES) xs.size - MAX_PARES else 0
        val n = xs.size - usados
        if (n < 2) return OrdenObservado(null, null, n.coerceAtLeast(0))
        val mx = (usados until xs.size).sumOf { xs[it] } / n
        val my = (usados until xs.size).sumOf { ys[it] } / n
        var sxx = 0.0
        var sxy = 0.0
        for (i in usados until xs.size) {
            sxx += (xs[i] - mx) * (xs[i] - mx)
            sxy += (xs[i] - mx) * (ys[i] - my)
        }
        if (sxx < 1e-12) return OrdenObservado(null, null, n)
        val p = sxy / sxx
        if (!p.isFinite()) return OrdenObservado(null, null, n)
        // λ con la pendiente ajustada: ln λ = media de (ln e_{k+1} − p ln e_k)
        val lambda = exp(my - p * mx)
        return OrdenObservado(p, lambda.takeIf { it.isFinite() }, n)
    }

    /** Los iterados son la columna `x` de la [traza] de un método de raíces. */
    fun desdeTraza(traza: Traza, raiz: Double): OrdenObservado {
        val c = traza.columnas.indexOf("x")
        if (c < 0) return OrdenObservado(null, null, 0)
        return estimar(DoubleArray(traza.filas.size) { traza.filas[it][c] }, raiz)
    }
}
