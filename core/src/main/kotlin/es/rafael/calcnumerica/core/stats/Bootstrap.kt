package es.rafael.calcnumerica.core.stats

import es.rafael.calcnumerica.core.plataforma.toDouble
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import kotlin.math.pow
import kotlin.math.sqrt

/** Lo que se estima con el bootstrap. */
enum class EstadisticoBootstrap { MEDIA, MEDIANA, DESVIACION }

/**
 * El resultado de un bootstrap: la estimación con los datos, el sesgo y el error estándar estimados con las réplicas, el intervalo percentil y el
 * BCa al [nivel] (BCa `null` si no está definido: todas las réplicas a un lado de la estimación), las réplicas y la semilla con la que se repite.
 */
class IntervaloBootstrap internal constructor(
    val estadistico: EstadisticoBootstrap,
    val estimacion: Double,
    val sesgo: Double,
    val errorEstandar: Double,
    val percentil: Pair<Double, Double>,
    val bca: Pair<Double, Double>?,
    val nivel: Double,
    val semilla: Long,
    /** El sesgo z₀ y la aceleración a del BCa. */
    val z0: Double?,
    val aceleracion: Double?,
    replicas: DoubleArray,
) : ConSalidas {
    private val rep = replicas.copyOf()
    val replicas: DoubleArray get() = rep.copyOf()

    override fun salidas() = listOfNotNull(
        Salida("intervalo percentil", Valor.Vector(doubleArrayOf(percentil.first, percentil.second))),
        Salida("estimación", Valor.Escalar(estimacion)),
        bca?.let { Salida("intervalo BCa", Valor.Vector(doubleArrayOf(it.first, it.second))) },
        Salida("error estándar", Valor.Escalar(errorEstandar)),
        Salida("sesgo", Valor.Escalar(sesgo)),
        Salida("réplicas", Valor.Vector(rep)),
    )

    override fun toString() = "IntervaloBootstrap(${percentil}, bca=$bca)"
}

/**
 * Bootstrap no paramétrico (Efron, 1979) con el generador SplitMix64 de la app y una semilla, así que con la misma semilla da EXACTAMENTE lo
 * mismo en la JVM y en el móvil. Intervalos:
 * - **percentil**: los cuantiles α/2 y 1 − α/2 de las réplicas (tipo 7);
 * - **BCa** (Efron, *JASA* 82, 1987; Efron y Tibshirani, *An Introduction to the Bootstrap*, 1993, §14.3): los cuantiles α₁ = Φ(z₀ + (z₀ + z_α)/(1 −
 *   a(z₀ + z_α))) y α₂, con el sesgo z₀ = Φ⁻¹(#{θ* < θ̂}/B) (los empates cuentan la mitad) y la aceleración a del jackknife.
 */
object Bootstrap {
    const val MIN_REPLICAS = 100
    const val MAX_REPLICAS = 1_000_000

    fun intervalo(x: DoubleArray, estadistico: EstadisticoBootstrap, nivel: Double, replicas: Int, semilla: Long, ctx: ContextoCalculo): Resultado<IntervaloBootstrap> {
        val n = x.size
        val minimo = if (estadistico == EstadisticoBootstrap.DESVIACION) 3 else 2
        if (n < minimo) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hacen falta al menos $minimo datos"))
        if (x.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("datos", "hay un dato que no es un número finito"))
        if (!(nivel > 0 && nivel < 1)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("nivel", "debe estar entre 0 y 1 (0,95 = 95 %)"))
        if (replicas !in MIN_REPLICAS..MAX_REPLICAS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("réplicas", "deben estar entre $MIN_REPLICAS y $MAX_REPLICAS"))
        ctx.reservarCeldas(replicas.toLong() + 2L * n)
        val theta = calcular(x, estadistico)
        val rng = Rng(semilla)
        val muestra = DoubleArray(n)
        val t = DoubleArray(replicas)
        for (b in 0 until replicas) {
            if (b and 63 == 0) { ctx.punto(); ctx.progreso(b.toDouble() / replicas, null) }
            for (i in 0 until n) muestra[i] = x[rng.siguienteInt(n)]
            t[b] = calcular(muestra, estadistico)
        }
        val ordenadas = t.sortedArray()
        val alfa = 1 - nivel
        val perc = cuantil(ordenadas, alfa / 2) to cuantil(ordenadas, 1 - alfa / 2)
        val media = Descriptiva.sumaNeumaier(t) / replicas
        var s2 = 0.0
        for (v in t) s2 += (v - media) * (v - media)
        val se = sqrt(s2 / (replicas - 1))
        val avisos = ArrayList<Aviso>()
        // BCa
        var menores = 0.0
        for (v in t) if (v < theta) menores += 1.0 else if (v == theta) menores += 0.5
        val fraccion = menores / replicas
        var bca: Pair<Double, Double>? = null
        var z0: Double? = null
        var a: Double? = null
        if (fraccion > 0 && fraccion < 1) {
            val z = Normal.cuantil(fraccion)
            // jackknife
            val jack = DoubleArray(n)
            val sinUno = DoubleArray(n - 1)
            for (i in 0 until n) {
                if (i and 255 == 0) ctx.punto()
                var k = 0
                for (j in 0 until n) if (j != i) sinUno[k++] = x[j]
                jack[i] = calcular(sinUno, estadistico)
            }
            val mj = Descriptiva.sumaNeumaier(jack) / n
            var num = 0.0
            var den = 0.0
            for (v in jack) { val d = mj - v; num += d * d * d; den += d * d }
            val acel = if (den > 0) num / (6 * den.pow(1.5)) else 0.0
            fun ajustado(q: Double): Double {
                val zq = Normal.cuantil(q)
                return Normal.cdf(z + (z + zq) / (1 - acel * (z + zq)))
            }
            val a1 = ajustado(alfa / 2)
            val a2 = ajustado(1 - alfa / 2)
            if (a1.isFinite() && a2.isFinite() && a1 < a2) {
                bca = cuantil(ordenadas, a1) to cuantil(ordenadas, a2)
                z0 = z
                a = acel
                if (a1 < 1.0 / replicas || a2 > 1 - 1.0 / replicas) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "El BCa usa un cuantil extremo de las réplicas: conviene subir el número de réplicas."))
            }
        }
        if (bca == null) avisos.add(Aviso(CodigoAviso.GENERAL, "El intervalo BCa no está definido (todas las réplicas quedan a un lado de la estimación, o el ajuste no es válido): solo hay el percentil."))
        if (n < 10) avisos.add(Aviso(CodigoAviso.GENERAL, "Con $n datos el bootstrap solo ve $n valores distintos: sus intervalos son poco fiables."))
        return Resultado.exito(
            IntervaloBootstrap(estadistico, theta, media - theta, se, perc, bca, nivel, semilla, z0, a, t),
            CriterioParada.MetodoDirecto, MetodoId.ESTAD_BOOTSTRAP, avisos = avisos,
        )
    }

    internal fun calcular(x: DoubleArray, e: EstadisticoBootstrap): Double = when (e) {
        EstadisticoBootstrap.MEDIA -> Descriptiva.sumaNeumaier(x) / x.size
        EstadisticoBootstrap.MEDIANA -> cuantil(x.sortedArray(), 0.5)
        EstadisticoBootstrap.DESVIACION -> {
            val m = Descriptiva.sumaNeumaier(x) / x.size
            var s1 = 0.0
            var s2 = 0.0
            for (v in x) { val d = v - m; s1 += d; s2 += d * d }
            sqrt(maxOf(0.0, (s2 - s1 * s1 / x.size) / (x.size - 1)))
        }
    }

    /** Cuantil de tipo 7 (el de R y Excel) de un vector ORDENADO. */
    internal fun cuantil(o: DoubleArray, p: Double): Double {
        val h = (o.size - 1) * p
        val lo = h.toInt().coerceIn(0, o.size - 1)
        val hi = minOf(lo + 1, o.size - 1)
        return o[lo] + (h - lo) * (o[hi] - o[lo])
    }
}
