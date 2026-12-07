package es.rafael.calcnumerica.core.signal

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sign
import kotlin.math.sqrt

enum class FamiliaOndicula(val h: DoubleArray) {
    HAAR(doubleArrayOf(1 / sqrt(2.0), 1 / sqrt(2.0))),
    DAUBECHIES4(doubleArrayOf((1 + sqrt(3.0)) / (4 * sqrt(2.0)), (3 + sqrt(3.0)) / (4 * sqrt(2.0)), (3 - sqrt(3.0)) / (4 * sqrt(2.0)), (1 - sqrt(3.0)) / (4 * sqrt(2.0))));

    /** El filtro de detalle (espejo en cuadratura): gₖ = (−1)ᵏ h_{L−1−k}. */
    val g: DoubleArray get() = DoubleArray(h.size) { k -> (if (k % 2 == 0) 1.0 else -1.0) * h[h.size - 1 - k] }
}

/**
 * La transformada: la [aproximacion] del nivel más grueso y los [detalles] de cada nivel (del más fino, 0, al más grueso). Tras eliminar ruido,
 * [reconstruida] es la señal limpia, [umbral] el usado y [sigma] la σ del ruido estimada.
 */
class TransformadaOndiculas internal constructor(
    val familia: FamiliaOndicula,
    val aproximacion: DoubleArray,
    val detalles: List<DoubleArray>,
    val reconstruida: DoubleArray,
    val umbral: Double?,
    val sigma: Double?,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOfNotNull(
        Salida("aproximación", Valor.Vector(aproximacion)),
        Salida("señal reconstruida", Valor.Vector(reconstruida)),
        umbral?.let { Salida("umbral", Valor.Escalar(it)) },
    )
}

/**
 * **Ondículas discretas ortogonales** (fase 25H; Daubechies, *Ten Lectures on Wavelets*, 1992; Mallat, *A Wavelet Tour of Signal Processing*,
 * cap. 7): Haar y Daubechies-4 con el algoritmo piramidal de Mallat y extensión periódica; la transformada es ortogonal (Parseval) y se invierte
 * exactamente. **Eliminación de ruido** de Donoho y Johnstone (1994): umbral suave universal λ = σ√(2 ln n) con σ = mediana|d₁|/0,6745.
 */
object Ondiculas {
    private fun paso(x: DoubleArray, f: FamiliaOndicula): Pair<DoubleArray, DoubleArray> {
        val n = x.size; val m = n / 2
        val h = f.h; val g = f.g
        val a = DoubleArray(m); val d = DoubleArray(m)
        for (k in 0 until m) for (j in h.indices) {
            val v = x[(2 * k + j) % n]
            a[k] += h[j] * v; d[k] += g[j] * v
        }
        return a to d
    }

    private fun pasoInverso(a: DoubleArray, d: DoubleArray, f: FamiliaOndicula): DoubleArray {
        val m = a.size; val n = 2 * m
        val h = f.h; val g = f.g
        val x = DoubleArray(n)
        for (k in 0 until m) for (j in h.indices) x[(2 * k + j) % n] += h[j] * a[k] + g[j] * d[k]
        return x
    }

    private fun validar(x: DoubleArray, niveles: Int): ErrorNumerico.ParametroInvalido? = when {
        niveles < 1 -> ErrorNumerico.ParametroInvalido("niveles", "al menos 1")
        x.size % (1 shl niveles.coerceAtMost(30)) != 0 || x.size < (1 shl niveles.coerceAtMost(30)) -> ErrorNumerico.ParametroInvalido("niveles", "la longitud (${x.size}) debe ser múltiplo de 2^$niveles")
        x.any { !it.isFinite() } -> ErrorNumerico.ParametroInvalido("señal", "valores finitos")
        else -> null
    }

    fun transformar(x: DoubleArray, familia: FamiliaOndicula, niveles: Int): Resultado<TransformadaOndiculas> {
        validar(x, niveles)?.let { return Resultado.fallo(it) }
        var a = x.copyOf()
        val det = ArrayList<DoubleArray>()
        repeat(niveles) { val (na, d) = paso(a, familia); det.add(d); a = na }
        return Resultado.exito(TransformadaOndiculas(familia, a, det, x.copyOf(), null, null), CriterioParada.MetodoDirecto, MetodoId.SENAL_ONDICULAS, iteraciones = niveles)
    }

    fun inversa(t: TransformadaOndiculas): DoubleArray {
        var a = t.aproximacion.copyOf()
        for (d in t.detalles.reversed()) a = pasoInverso(a, d, t.familia)
        return a
    }

    fun eliminarRuido(x: DoubleArray, familia: FamiliaOndicula, niveles: Int): Resultado<TransformadaOndiculas> {
        val r = transformar(x, familia, niveles)
        if (r !is Resultado.Exito) return r
        val t = r.valor
        val fino = t.detalles[0].map { abs(it) }.sorted()
        val mediana = if (fino.size % 2 == 1) fino[fino.size / 2] else (fino[fino.size / 2 - 1] + fino[fino.size / 2]) / 2
        val sigma = mediana / 0.6745
        val lambda = sigma * sqrt(2 * ln(x.size.toDouble()))
        val det = t.detalles.map { d -> DoubleArray(d.size) { val v = d[it]; sign(v) * maxOf(abs(v) - lambda, 0.0) } }
        val limpia = inversa(TransformadaOndiculas(familia, t.aproximacion, det, x, null, null))
        return Resultado.exito(TransformadaOndiculas(familia, t.aproximacion, det, limpia, lambda, sigma), CriterioParada.MetodoDirecto, MetodoId.SENAL_ONDICULAS, iteraciones = niveles)
    }
}
