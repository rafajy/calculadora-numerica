package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cbrt
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Un histograma: [bordes] (k + 1, crecientes) y [cuentas] (k); el último intervalo es cerrado. */
class Histograma(val bordes: DoubleArray, val cuentas: IntArray)

/** La descriptiva de un conjunto de datos (fase 17C). La varianza es la MUESTRAL (n − 1); con un solo dato no hay. */
class Descripcion internal constructor(
    val n: Int,
    val media: Double,
    val varianzaOpcional: Double?,
    val minimo: Double,
    val q1: Double,
    val mediana: Double,
    val q3: Double,
    val maximo: Double,
    val histograma: Histograma,
) : ConSalidas {
    val varianza: Double get() = varianzaOpcional ?: Double.NaN
    val desviacion: Double? get() = varianzaOpcional?.let { sqrt(it) }

    override fun salidas(): List<Salida> = listOfNotNull(
        Salida("media", Valor.Escalar(media)),
        desviacion?.let { Salida("desviación típica", Valor.Escalar(it)) },
        varianzaOpcional?.let { Salida("varianza", Valor.Escalar(it)) },
        Salida("n", Valor.Escalar(n.toDouble())),
        Salida("mínimo", Valor.Escalar(minimo)),
        Salida("Q1", Valor.Escalar(q1)),
        Salida("mediana", Valor.Escalar(mediana)),
        Salida("Q3", Valor.Escalar(q3)),
        Salida("máximo", Valor.Escalar(maximo)),
        Salida(
            "histograma",
            Valor.Tabla(listOf("desde", "hasta", "frecuencia"), histograma.cuentas.indices.map { doubleArrayOf(histograma.bordes[it], histograma.bordes[it + 1], histograma.cuentas[it].toDouble()) }),
        ),
    )

    override fun toString() = "Descripcion(n=$n, media=$media)"
}

/**
 * Estadística descriptiva (fase 17C):
 * - **media** con la suma compensada de Neumaier y **varianza muestral** por dos pasadas CORREGIDA (Chan, Golub y LeVeque, *Algorithms for computing
 *   the sample variance*, Am. Stat. 37, 1983): Σ(x − x̄)² − (Σ(x − x̄))²/n, que no pierde cifras aunque los datos tengan un desplazamiento enorme;
 *   se comprueba con el algoritmo de Welford (1962);
 * - **cuartiles de tipo 7** (Hyndman y Fan, 1996: los de R, NumPy y CUARTIL.INC de Excel): interpolación lineal en (n − 1)·p;
 * - **histograma** con la anchura de Freedman y Diaconis (1981), 2·RIC·n^(−1/3), o la regla de Sturges si el recorrido intercuartílico es 0.
 */
object Descriptiva {
    /** Máximo de intervalos del histograma. */
    const val MAX_INTERVALOS = 60

    /** La mediana (cuantil 0,5 de tipo 7) de unos datos cualesquiera (fase 21K). */
    fun mediana(datos: DoubleArray): Double = Bootstrap.cuantil(datos.sortedArray(), 0.5)

    fun de(datos: DoubleArray): Resultado<Descripcion> {
        if (datos.isEmpty()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "no hay ningún dato"))
        if (datos.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hay un dato que no es un número finito"))
        val n = datos.size
        val media = sumaNeumaier(datos) / n
        val avisos = ArrayList<Aviso>()
        var varianza: Double? = null
        var comprobacion: Comprobacion? = null
        if (n >= 2) {
            var s2 = 0.0
            var s1 = 0.0
            for (x in datos) { val d = x - media; s1 += d; s2 += d * d }
            val v = max(0.0, (s2 - s1 * s1 / n) / (n - 1))
            varianza = v
            val w = welford(datos)
            val disc = abs(v - w) / max(v, Double.MIN_VALUE)
            comprobacion = Comprobacion("la varianza por el algoritmo de Welford coincide", disc <= 1e-8 || abs(v - w) <= 1e-300, disc)
        } else {
            avisos.add(Aviso(CodigoAviso.GENERAL, "Con un solo dato no hay varianza muestral (divide entre n − 1 = 0)."))
        }
        val orden = datos.sortedArray()
        fun cuantil(p: Double): Double {
            val h = (n - 1) * p
            val lo = h.toInt()
            val hi = min(lo + 1, n - 1)
            return orden[lo] + (h - lo) * (orden[hi] - orden[lo])
        }
        val q1 = cuantil(0.25)
        val q3 = cuantil(0.75)
        return Resultado.exito(
            Descripcion(n, media, varianza, orden[0], q1, cuantil(0.5), q3, orden[n - 1], histograma(orden, q3 - q1)),
            CriterioParada.MetodoDirecto, MetodoId.ESTAD_DESCRIPTIVA,
            avisos = avisos, comprobacion = comprobacion,
        )
    }

    /** Suma compensada de Neumaier (1974). */
    internal fun sumaNeumaier(x: DoubleArray): Double {
        var s = 0.0
        var c = 0.0
        for (v in x) {
            val t = s + v
            c += if (abs(s) >= abs(v)) (s - t) + v else (v - t) + s
            s = t
        }
        return s + c
    }

    /** Varianza muestral por el algoritmo de una pasada de Welford (1962). */
    private fun welford(x: DoubleArray): Double {
        var m = 0.0
        var m2 = 0.0
        for ((k, v) in x.withIndex()) {
            val d = v - m
            m += d / (k + 1)
            m2 += d * (v - m)
        }
        return m2 / (x.size - 1)
    }

    private fun histograma(orden: DoubleArray, ric: Double): Histograma {
        val n = orden.size
        val a = orden[0]
        val b = orden[n - 1]
        if (a == b) return Histograma(doubleArrayOf(a - 0.5, b + 0.5), intArrayOf(n))
        val ancho = 2 * ric / cbrt(n.toDouble())
        val k = if (ancho > 0) ceil((b - a) / ancho).toInt() else ceil(ln(n.toDouble()) / ln(2.0)).toInt() + 1
        val intervalos = k.coerceIn(1, MAX_INTERVALOS)
        val bordes = DoubleArray(intervalos + 1) { if (it == intervalos) b else a + (b - a) * it / intervalos }
        val cuentas = IntArray(intervalos)
        for (x in orden) {
            var i = ((x - a) / (b - a) * intervalos).toInt()
            if (i >= intervalos) i = intervalos - 1
            cuentas[i]++
        }
        return Histograma(bordes, cuentas)
    }
}
