package es.rafael.calcnumerica.core.bio

import es.rafael.calcnumerica.core.plataforma.toDouble
import java.lang.Math
import es.rafael.calcnumerica.core.formato.formatearRaiz
import es.rafael.calcnumerica.core.common.Aviso
import es.rafael.calcnumerica.core.common.CodigoAviso
import es.rafael.calcnumerica.core.common.Comprobacion
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ContextoLimitado
import es.rafael.calcnumerica.core.common.CriterioParada
import es.rafael.calcnumerica.core.common.ErrorEstimado
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Rng
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.stats.ChiCuadrado
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** El contraste de Hardy–Weinberg de unos recuentos genotípicos AA, Aa, aa. */
class ContrasteHardyWeinberg internal constructor(
    val observados: DoubleArray,
    val esperados: DoubleArray,
    val p: Double,
    val chi2: Double,
    val pValorChi2: Double,
    /** El p-valor de la prueba exacta (Wigginton, Cutler y Abecasis, 2005): suma de las probabilidades ≤ la observada. */
    val pValorExacto: Double,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("p (frecuencia de A)", Valor.Escalar(p)), Salida("χ²", Valor.Escalar(chi2)), Salida("p-valor (χ², 1 g.l.)", Valor.Escalar(pValorChi2)),
        Salida("p-valor exacto", Valor.Escalar(pValorExacto)), Salida("esperados", Valor.Vector(esperados)),
    )
}

/** Un equilibrio de la recursión de selección: la frecuencia p* y si es estable. */
class EquilibrioGenetico(val p: Double, val estable: Boolean)

/** La trayectoria determinista p(t) con selección y mutación, y sus equilibrios. */
class SeleccionGenetica internal constructor(val p: DoubleArray, val equilibrios: List<EquilibrioGenetico>, val eficaciaMedia: DoubleArray) : ConSalidas {
    override fun salidas(): List<Salida> = buildList {
        add(Salida("p final", Valor.Escalar(p.last())))
        add(Salida("p(t)", Valor.Tabla(listOf("t", "p", "w̄"), p.indices.map { doubleArrayOf(it.toDouble(), p[it], eficaciaMedia[it]) })))
        if (equilibrios.isNotEmpty()) add(Salida("equilibrios", Valor.Vector(DoubleArray(equilibrios.size) { equilibrios[it].p })))
    }
}

/**
 * Wright–Fisher con [replicas] réplicas: unas cuantas trayectorias, la probabilidad de fijación de A con su intervalo de confianza al 95 %
 * (Wilson), la de pérdida, el tiempo medio hasta la fijación (de las que fijan) y el histograma de los tiempos de absorción.
 */
class WrightFisher internal constructor(
    val generaciones: Int,
    val trayectorias: List<DoubleArray>,
    val replicas: Int,
    val fijadas: Int,
    val perdidas: Int,
    val probabilidadFijacion: Double,
    val intervalo: Pair<Double, Double>,
    val tiempoMedioFijacion: Double?,
    val tiempos: IntArray,
) : ConSalidas {
    val sinAbsorber: Int get() = replicas - fijadas - perdidas

    override fun salidas(): List<Salida> = buildList {
        add(Salida("probabilidad de fijación", Valor.Escalar(probabilidadFijacion)))
        add(Salida("IC 95 %", Valor.Vector(doubleArrayOf(intervalo.first, intervalo.second))))
        tiempoMedioFijacion?.let { add(Salida("tiempo medio de fijación", Valor.Escalar(it))) }
        add(Salida("trayectorias", Valor.Tabla(listOf("t") + trayectorias.indices.map { "réplica ${it + 1}" }, (0..generaciones).map { t -> doubleArrayOf(t.toDouble()) + DoubleArray(trayectorias.size) { trayectorias[it][t] } })))
    }
}

/**
 * **Genética de poblaciones** (fase 26G, PB04; Hartl y Clark, *Principles of Population Genetics*, 4.ª ed., 2007; Ewens, *Mathematical
 * Population Genetics*, 2004):
 * - **Hardy–Weinberg**: con apareamiento aleatorio, las frecuencias genotípicas son p², 2pq, q² desde la primera generación. Contraste por χ²
 *   (1 grado de libertad, 17C) y por la **prueba exacta** de Wigginton, Cutler y Abecasis (*Am. J. Hum. Genet.* 76, 2005): la probabilidad de
 *   cada número de heterocigotos dados los alelos, por la recurrencia de Levene, sumando las ≤ la observada.
 * - **Selección y mutación** (determinista): p′ = (p²w_AA + pq·w_Aa)/w̄ y luego la mutación p″ = (1 − μ)p′ + ν(1 − p′). Sin mutación, el
 *   equilibrio interior es p* = (w_Aa − w_aa)/(2w_Aa − w_AA − w_aa), estable si el heterocigoto es el más eficaz (sobredominancia).
 * - **Wright–Fisher**: 2N copias; cada generación, la frecuencia tras la selección y la mutación y un muestreo binomial B(2N, p) con la
 *   binomial exacta del `Rng` (BTRD). Probabilidad de fijación con su IC de Wilson; sin selección vale p₀ (Kimura, 1962).
 */
object Genetica {
    const val MAX_N = 1_000_000
    const val MAX_GENERACIONES = 100_000
    const val MAX_REPLICAS = 100_000
    const val MAX_TRAYECTORIAS = 12

    fun hardyWeinberg(aa: Long, ab: Long, bb: Long): Resultado<ContrasteHardyWeinberg> {
        if (aa < 0 || ab < 0 || bb < 0) return Resultado.fallo(ErrorNumerico.ParametroInvalido("recuentos", "deben ser enteros ≥ 0"))
        val n = aa + ab + bb
        if (n < 1) return Resultado.fallo(ErrorNumerico.ParametroInvalido("recuentos", "hace falta al menos un individuo"))
        if (n > 50_000_000) return Resultado.fallo(ErrorNumerico.ParametroInvalido("recuentos", "como mucho 5·10⁷ individuos"))
        val nA = 2 * aa + ab
        val p = nA.toDouble() / (2 * n)
        val q = 1 - p
        val esperados = doubleArrayOf(n * p * p, 2 * n * p * q, n * q * q)
        val obs = doubleArrayOf(aa.toDouble(), ab.toDouble(), bb.toDouble())
        val avisos = ArrayList<Aviso>()
        if (p == 0.0 || p == 1.0) {
            return Resultado.exito(ContrasteHardyWeinberg(obs, esperados, p, 0.0, 1.0, 1.0), CriterioParada.MetodoDirecto, MetodoId.BIO_HARDY_WEINBERG,
                avisos = listOf(Aviso(CodigoAviso.GENERAL, "Solo hay un alelo: la población está trivialmente en equilibrio.")))
        }
        val chi2 = (0..2).sumOf { (obs[it] - esperados[it]).let { d -> d * d } / esperados[it] }
        val pChi = ChiCuadrado.supervivencia(chi2, 1.0)
        if (esperados.any { it < 5 }) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "Algún recuento esperado es menor que 5: el χ² es poco fiable; use la prueba exacta."))
        val exacto = pruebaExacta(ab, min(nA, 2 * n - nA), n)
        return Resultado.exito(
            ContrasteHardyWeinberg(obs, esperados, p, chi2, pChi, exacto), CriterioParada.MetodoDirecto, MetodoId.BIO_HARDY_WEINBERG,
            avisos = avisos,
            comprobacion = Comprobacion("los esperados suman n y sus frecuencias alélicas son las observadas", abs(esperados.sum() - n) <= 1e-9 * n, abs(esperados.sum() - n) / n),
        )
    }

    /**
     * La prueba exacta: con nRaro copias del alelo menos frecuente y n individuos, P(h heterocigotos) por la recurrencia de Levene
     * P(h−2)/P(h) = h(h−1)/(4·(homRaros+1)·(homComunes+1)); se normaliza y se suman las P ≤ P(observado).
     */
    private fun pruebaExacta(het: Long, nRaro: Long, n: Long): Double {
        if (nRaro > 2_000_000) return Double.NaN
        val maxHet = nRaro.toInt()
        val probs = DoubleArray(maxHet + 1)
        // el punto de partida: el número de heterocigotos más probable (de la misma paridad que nRaro)
        var mid = (nRaro * (2 * n - nRaro) / (2 * n)).toInt()
        if ((mid % 2) != (nRaro % 2).toInt()) mid++
        mid = min(mid, maxHet)
        probs[mid] = 1.0
        var suma = 1.0
        var h = mid
        var homR = (nRaro - mid) / 2
        var homC = n - h - homR
        while (h >= 2) {
            probs[h - 2] = probs[h] * h * (h - 1) / (4.0 * (homR + 1) * (homC + 1))
            suma += probs[h - 2]
            h -= 2
            homR++
            homC++
        }
        h = mid
        homR = (nRaro - mid) / 2
        homC = n - h - homR
        while (h <= maxHet - 2) {
            probs[h + 2] = probs[h] * 4.0 * homR * homC / ((h + 2.0) * (h + 1.0))
            suma += probs[h + 2]
            h += 2
            homR--
            homC--
        }
        val obs = probs[het.toInt().coerceIn(0, maxHet)] / suma
        var p = 0.0
        for (x in probs) {
            val px = x / suma
            if (px <= obs * (1 + 1e-12)) p += px
        }
        return min(1.0, p)
    }

    private fun validarEficacias(w: DoubleArray): ErrorNumerico? =
        if (w.size != 3 || w.any { !(it >= 0) || !it.isFinite() } || w.all { it == 0.0 }) ErrorNumerico.ParametroInvalido("eficacias", "tres números ≥ 0 (AA, Aa, aa), no todos 0") else null

    /** Un paso: selección y luego mutación (μ: A → a, ν: a → A). */
    internal fun paso(p: Double, w: DoubleArray, mu: Double, nu: Double): Double {
        val q = 1 - p
        val wm = p * p * w[0] + 2 * p * q * w[1] + q * q * w[2]
        val ps = if (wm > 0) (p * p * w[0] + p * q * w[1]) / wm else p
        return ((1 - mu) * ps + nu * (1 - ps)).coerceIn(0.0, 1.0)
    }

    fun seleccion(p0: Double, w: DoubleArray, mu: Double, nu: Double, generaciones: Int, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<SeleccionGenetica> {
        if (!(p0 in 0.0..1.0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("p₀", "entre 0 y 1"))
        validarEficacias(w)?.let { return Resultado.fallo(it) }
        if (!(mu in 0.0..1.0) || !(nu in 0.0..1.0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("mutación", "las tasas entre 0 y 1"))
        if (generaciones !in 1..MAX_GENERACIONES) return Resultado.fallo(ErrorNumerico.ParametroInvalido("generaciones", "entre 1 y $MAX_GENERACIONES"))
        val p = DoubleArray(generaciones + 1)
        val wm = DoubleArray(generaciones + 1)
        p[0] = p0
        for (t in 0..generaciones) {
            val q = 1 - p[t]
            wm[t] = p[t] * p[t] * w[0] + 2 * p[t] * q * w[1] + q * q * w[2]
            if (t < generaciones) {
                if (t % 1024 == 0) ctx.punto()
                p[t + 1] = paso(p[t], w, mu, nu)
            }
        }
        val eq = equilibrios(w, mu, nu)
        val avisos = ArrayList<Aviso>()
        val ultimo = abs(p[generaciones] - p[generaciones - 1])
        if (ultimo > 1e-9 && eq.isNotEmpty()) avisos.add(Aviso(CodigoAviso.GENERAL, "La frecuencia aún cambia al final (Δp = ${"%.2e".formatearRaiz(ultimo)} por generación): no ha llegado al equilibrio."))
        // comprobación: el equilibrio estable más cercano al final es un punto fijo de la recursión
        val cerca = eq.filter { it.estable }.minByOrNull { abs(it.p - p.last()) }
        val comp = cerca?.let { e -> abs(paso(e.p, w, mu, nu) - e.p).let { Comprobacion("el equilibrio estable p* = ${"%.6g".formatearRaiz(e.p)} es un punto fijo de la recursión", it <= 1e-12, it) } }
        return Resultado.exito(SeleccionGenetica(p, eq, wm), CriterioParada.MetodoDirecto, MetodoId.BIO_SELECCION, iteraciones = generaciones, avisos = avisos, comprobacion = comp)
    }

    /**
     * Los equilibrios de la recursión. Sin mutación: p = 0, p = 1 y el interior (si está en (0, 1)), con la estabilidad por la derivada de la
     * recursión (|f′(p*)| < 1, por diferencias centradas). Con mutación: las raíces de f(p) − p en [0, 1] por malla y bisección.
     */
    internal fun equilibrios(w: DoubleArray, mu: Double, nu: Double): List<EquilibrioGenetico> {
        val candidatos = ArrayList<Double>()
        if (mu == 0.0 && nu == 0.0) {
            candidatos.add(0.0)
            candidatos.add(1.0)
            val den = 2 * w[1] - w[0] - w[2]
            if (den != 0.0) {
                val pe = (w[1] - w[2]) / den
                if (pe > 0 && pe < 1) candidatos.add(pe)
            }
        } else {
            val g = { p: Double -> paso(p, w, mu, nu) - p }
            val m = 2000
            for (i in 0 until m) {
                var a = i.toDouble() / m
                var b = (i + 1.0) / m
                var ga = g(a)
                val gb = g(b)
                if (ga == 0.0) { candidatos.add(a); continue }
                if (ga * gb < 0) {
                    repeat(200) {
                        val c = 0.5 * (a + b)
                        val gc = g(c)
                        if (ga * gc <= 0) b = c else { a = c; ga = gc }
                    }
                    candidatos.add(0.5 * (a + b))
                }
            }
            if (g(1.0) == 0.0) candidatos.add(1.0)
        }
        return candidatos.sorted().map { pe ->
            val h = 1e-6
            val d = (paso(min(pe + h, 1.0), w, mu, nu) - paso(max(pe - h, 0.0), w, mu, nu)) / (min(pe + h, 1.0) - max(pe - h, 0.0))
            EquilibrioGenetico(pe, abs(d) < 1 - 1e-9)
        }
    }

    /**
     * Wright–Fisher con N individuos diploides (2N copias), frecuencia inicial [p0], eficacias [w] y mutación, durante [generaciones] o hasta la
     * absorción, en [replicas] réplicas con la [semilla].
     */
    fun wrightFisher(
        n: Int, p0: Double, w: DoubleArray, mu: Double, nu: Double, generaciones: Int, replicas: Int, semilla: Long,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<WrightFisher> {
        if (n !in 1..MAX_N) return Resultado.fallo(ErrorNumerico.ParametroInvalido("N", "entre 1 y $MAX_N individuos"))
        if (!(p0 in 0.0..1.0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("p₀", "entre 0 y 1"))
        validarEficacias(w)?.let { return Resultado.fallo(it) }
        if (!(mu in 0.0..1.0) || !(nu in 0.0..1.0)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("mutación", "las tasas entre 0 y 1"))
        if (generaciones !in 1..MAX_GENERACIONES) return Resultado.fallo(ErrorNumerico.ParametroInvalido("generaciones", "entre 1 y $MAX_GENERACIONES"))
        if (replicas !in 1..MAX_REPLICAS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("réplicas", "entre 1 y $MAX_REPLICAS"))
        if (generaciones.toLong() * replicas > 50_000_000L) return Resultado.fallo(ErrorNumerico.ParametroInvalido("réplicas", "generaciones × réplicas como mucho 5·10⁷"))
        val copias = 2 * n
        val rng = Rng(semilla)
        val guardadas = min(replicas, MAX_TRAYECTORIAS)
        val tray = List(guardadas) { DoubleArray(generaciones + 1) }
        val tiempos = ArrayList<Int>()
        var fijadas = 0
        var perdidas = 0
        var sumaT = 0.0
        val conMutacion = mu > 0 || nu > 0
        for (r in 0 until replicas) {
            ctx.punto()
            ctx.progreso(r.toDouble() / replicas, null)
            var k = Math.round(p0 * copias).toInt()
            if (r < guardadas) tray[r][0] = k.toDouble() / copias
            var t = 0
            while (t < generaciones) {
                val p = k.toDouble() / copias
                if (!conMutacion && (k == 0 || k == copias)) break
                k = rng.siguienteBinomial(copias, paso(p, w, mu, nu))
                t++
                if (r < guardadas) tray[r][t] = k.toDouble() / copias
            }
            ctx.contarEvaluaciones(t)
            if (r < guardadas) for (s in t + 1..generaciones) tray[r][s] = tray[r][t]
            if (!conMutacion) {
                if (k == copias) { fijadas++; sumaT += t; tiempos.add(t) } else if (k == 0) { perdidas++; tiempos.add(t) }
            }
        }
        val pf = fijadas.toDouble() / replicas
        val ic = wilson(fijadas, replicas)
        val avisos = ArrayList<Aviso>()
        if (conMutacion) avisos.add(Aviso(CodigoAviso.GENERAL, "Con mutación no hay absorción: la frecuencia fluctúa alrededor del equilibrio mutación-deriva; no se cuentan fijaciones."))
        val sinAbs = replicas - fijadas - perdidas
        if (!conMutacion && sinAbs > 0) avisos.add(Aviso(CodigoAviso.GENERAL, "$sinAbs réplicas no se fijaron ni se perdieron en $generaciones generaciones: la probabilidad de fijación es una cota inferior."))
        val neutral = w[0] == w[1] && w[1] == w[2] && !conMutacion
        val comp = if (neutral && sinAbs == 0) {
            val p0r = Math.round(p0 * copias).toDouble() / copias
            Comprobacion("neutral: la probabilidad de fijación es p₀ = ${"%.4g".formatearRaiz(p0r)} (Kimura): dentro del IC 99 %", p0r in wilson(fijadas, replicas, 2.5758).let { it.first..it.second }, abs(pf - p0r))
        } else null
        return Resultado.exito(
            WrightFisher(generaciones, tray, replicas, fijadas, perdidas, pf, ic, if (fijadas > 0) sumaT / fijadas else null, tiempos.toIntArray()),
            CriterioParada.MetodoDirecto, MetodoId.BIO_WRIGHT_FISHER,
            errorEstimado = ErrorEstimado(sqrt(pf * (1 - pf) / replicas), null, OrigenError.ERROR_ESTANDAR),
            avisos = avisos, comprobacion = comp,
        )
    }

    /** El intervalo de Wilson para k éxitos en n con el cuantil normal [z] (1,96: 95 %). */
    internal fun wilson(k: Int, n: Int, z: Double = 1.959963984540054): Pair<Double, Double> {
        val p = k.toDouble() / n
        val z2 = z * z
        val centro = (p + z2 / (2 * n)) / (1 + z2 / n)
        val semi = z * sqrt(p * (1 - p) / n + z2 / (4.0 * n * n)) / (1 + z2 / n)
        return max(0.0, centro - semi) to min(1.0, centro + semi)
    }

    /** Kimura (1962), tiempo medio hasta la fijación condicionado a fijarse (difusión, neutral): −4N(1 − p)ln(1 − p)/p. */
    fun tiempoFijacionKimura(n: Int, p: Double): Double = -4.0 * n * (1 - p) * ln(1 - p) / p
}
