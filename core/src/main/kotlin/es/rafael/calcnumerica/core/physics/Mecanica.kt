package es.rafael.calcnumerica.core.physics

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
import es.rafael.calcnumerica.core.roots.FuncionEscalar
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.OrigenError
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Salida
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.ode.CampoEdo
import es.rafael.calcnumerica.core.ode.FuncionEvento
import es.rafael.calcnumerica.core.ode.Integrador
import es.rafael.calcnumerica.core.ode.OpcionesEdo
import es.rafael.calcnumerica.core.ode.SistemaEdo
import es.rafael.calcnumerica.core.opt.BrentMin
import es.rafael.calcnumerica.core.opt.ParametrosMinimo
import es.rafael.calcnumerica.core.special.LambertW
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

// ---------------------------------------------------------------- péndulo simple

/**
 * El péndulo simple de amplitud θ₀ resuelto: el período exacto [periodo], el de pequeñas oscilaciones [periodoLineal] = 2π√(L/g), el que da
 * la integración de la EDO [periodoEdo], la curva T/T₀ frente a la amplitud y θ(t), θ′(t) durante dos períodos.
 */
class PenduloSimple internal constructor(
    val periodo: Double,
    val periodoLineal: Double,
    val periodoEdo: Double,
    /** T₀(1 + θ₀²/16 + 11θ₀⁴/3072): la serie de amplitud pequeña (para comparar). */
    val periodoSerie: Double,
    val amplitudes: DoubleArray,
    val cocientes: DoubleArray,
    val t: DoubleArray,
    val theta: DoubleArray,
    val omega: DoubleArray,
) : ConSalidas {
    val cociente: Double get() = periodo / periodoLineal

    override fun salidas(): List<Salida> = listOf(
        Salida("T", Valor.Escalar(periodo)), Salida("T₀ = 2π√(L/g)", Valor.Escalar(periodoLineal)), Salida("T/T₀", Valor.Escalar(cociente)),
        Salida("T por la EDO", Valor.Escalar(periodoEdo)), Salida("θ(t)", Valor.Tabla(listOf("t", "θ", "θ′"), t.indices.map { doubleArrayOf(t[it], theta[it], omega[it]) })),
    )
}

// ---------------------------------------------------------------- doble péndulo

/** Masas, longitudes y g del doble péndulo. */
data class ParametrosDoblePendulo(val m1: Double, val m2: Double, val l1: Double, val l2: Double, val g: Double)

/**
 * El doble péndulo integrado: instantes, ángulos y velocidades angulares (muestreados), la energía relativa E(t)/E₀ − 1, la trayectoria de la
 * segunda masa, la separación de una trayectoria vecina (θ₁ desplazado [delta]) y el exponente de Lyapunov que se estima de su pendiente.
 */
class DoblePendulo internal constructor(
    val parametros: ParametrosDoblePendulo,
    val t: DoubleArray,
    val theta1: DoubleArray,
    val theta2: DoubleArray,
    val omega1: DoubleArray,
    val omega2: DoubleArray,
    val derivaEnergia: DoubleArray,
    val energia0: Double,
    val separacion: DoubleArray,
    val delta: Double,
    /** La pendiente de ln(separación) frente a t mientras crece sin saturar; null si no hubo tramo de crecimiento. */
    val lyapunov: Double?,
    val pasos: Int,
) : ConSalidas {
    val derivaMaxima: Double get() = derivaEnergia.maxOf { abs(it) }

    fun x1(k: Int) = parametros.l1 * sin(theta1[k])
    fun y1(k: Int) = -parametros.l1 * cos(theta1[k])
    fun x2(k: Int) = x1(k) + parametros.l2 * sin(theta2[k])
    fun y2(k: Int) = y1(k) - parametros.l2 * cos(theta2[k])

    override fun salidas(): List<Salida> = buildList {
        add(Salida("trayectoria", Valor.Tabla(listOf("t", "θ₁", "θ₂", "ω₁", "ω₂"), t.indices.map { doubleArrayOf(t[it], theta1[it], theta2[it], omega1[it], omega2[it]) })))
        add(Salida("máx |E/E₀ − 1|", Valor.Escalar(derivaMaxima)))
        lyapunov?.let { add(Salida("exponente de Lyapunov (estimado)", Valor.Escalar(it))) }
    }
}

// ---------------------------------------------------------------- proyectil

enum class Rozamiento { NINGUNO, LINEAL, CUADRATICO }

/**
 * El proyectil lanzado desde el suelo con velocidad [v0] y ángulo [angulo] (radianes): su trayectoria, alcance, tiempo de vuelo y altura máxima;
 * el ángulo [anguloOptimo] de alcance máximo [alcanceMaximo] con su trayectoria, y la curva alcance frente al ángulo.
 */
class Proyectil internal constructor(
    val rozamiento: Rozamiento,
    val angulo: Double,
    val x: DoubleArray,
    val y: DoubleArray,
    val alcance: Double,
    val tiempoVuelo: Double,
    val alturaMaxima: Double,
    val anguloOptimo: Double,
    val alcanceMaximo: Double,
    val xOptima: DoubleArray,
    val yOptima: DoubleArray,
    val angulos: DoubleArray,
    val alcances: DoubleArray,
) : ConSalidas {
    override fun salidas(): List<Salida> = listOf(
        Salida("alcance", Valor.Escalar(alcance)), Salida("tiempo de vuelo", Valor.Escalar(tiempoVuelo)), Salida("altura máxima", Valor.Escalar(alturaMaxima)),
        Salida("ángulo óptimo (°)", Valor.Escalar(anguloOptimo * 180 / PI)), Salida("alcance máximo", Valor.Escalar(alcanceMaximo)),
        Salida("trayectoria", Valor.Tabla(listOf("x", "y"), x.indices.map { doubleArrayOf(x[it], y[it]) })),
    )
}

/**
 * **Mecánica** (fase 26D, PF01): el péndulo exacto, el doble péndulo y el proyectil.
 * - **Péndulo**: T = 4√(L/g)·K(m) con m = sin²(θ₀/2) y K la integral elíptica completa de primera especie (19D; Abramowitz y Stegun 17.3,
 *   Goldstein §3); se contrasta con la EDO θ″ = −(g/L)·sin θ integrada con RK45 hasta el evento θ = 0, que es T/4.
 * - **Doble péndulo**: las ecuaciones de Hamilton en las variables canónicas (θ₁, θ₂, p₁, p₂), con la matriz de masas M(θ) (p = M·ω), y el
 *   método de **Gauss–Legendre de 2 etapas** (orden 4), simpléctico para cualquier hamiltoniano (Hairer, Lubich y Wanner, *Geometric Numerical
 *   Integration*, §VI.4): el error de la energía queda acotado, sin deriva. Las etapas se resuelven por punto fijo hasta el redondeo.
 * - **Proyectil**: sin rozamiento y con rozamiento lineal con fórmula cerrada (el tiempo de vuelo con la W de Lambert, rama 0: u = A + W₀(−Ae^(−A)),
 *   A = 1 + kv₀ sin α/g; Warburton y Wang, *Am. J. Phys.* 72, 2004); con rozamiento cuadrático, la EDO con RK45 y el evento y = 0. El ángulo de
 *   alcance máximo, por Brent (5B) sobre −alcance(α).
 */
object Mecanica {
    private const val EPS = 2.220446049250313e-16
    const val MAX_PASOS = 2_000_000
    const val MAX_MUESTRAS = 4000

    fun pendulo(l: Double, g: Double, theta0: Double, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<PenduloSimple> {
        if (!(l > 0) || !l.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("L", "la longitud debe ser positiva"))
        if (!(g > 0) || !g.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("g", "la gravedad debe ser positiva"))
        if (!(theta0 > 0 && theta0 < PI)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("θ₀", "la amplitud debe estar entre 0 y 180° (en 180° el péndulo está en equilibrio inestable y no oscila)"))
        val w = sqrt(g / l)
        val t0 = 2 * PI / w
        val periodo = 4 / w * kAmplitud(theta0)
        if (!periodo.isFinite()) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("el período es infinito: la amplitud está demasiado cerca de 180°"))
        // la EDO hasta T/4 (θ = 0) y después dos períodos para la gráfica
        val sistema = SistemaEdo(listOf("θ", "θ′"), autonomo = true, campo = CampoEdo { _, y, dy -> dy[0] = y[1]; dy[1] = -w * w * sin(y[0]) })
        val cuarto = Integrador.resolver(
            MetodoId.EDO_RK45, sistema, 0.0, periodo, doubleArrayOf(theta0, 0.0),
            OpcionesEdo(rtol = 1e-12, comprobar = false, evento = FuncionEvento { _, y -> y[0] }, eventoTerminal = true), ctx,
        )
        val tEdo = when (cuarto) {
            is Resultado.Exito -> cuarto.valor.eventos.firstOrNull()?.t?.let { 4 * it }
            is Resultado.Fallo -> return Resultado.fallo(cuarto.error)
        } ?: return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "la EDO no llegó a θ = 0 en un período"))
        val serie = Integrador.resolver(MetodoId.EDO_RK45, sistema, 0.0, 2 * periodo, doubleArrayOf(theta0, 0.0), OpcionesEdo(rtol = 1e-10, comprobar = false, puntosSalida = 401), ctx)
        val sol = (serie as? Resultado.Exito)?.valor ?: return Resultado.fallo((serie as Resultado.Fallo).error)
        val ys = sol.y
        // la curva T/T₀ en (0°, 179°]
        val amps = DoubleArray(179) { (it + 1).toDouble() }
        val coc = DoubleArray(amps.size) { 2 / PI * kAmplitud(amps[it] * PI / 180) }
        val s2 = theta0 * theta0
        val tSerie = t0 * (1 + s2 / 16 + 11 * s2 * s2 / 3072)
        val disc = abs(tEdo - periodo) / periodo
        val avisos = ArrayList<Aviso>()
        if (theta0 >= 170 * PI / 180 - 1e-12) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "Con amplitudes cercanas a 180° el período crece sin límite (K(m) → ∞ como ln(4/√(1 − m))): pequeños cambios de θ₀ lo cambian mucho."))
        return Resultado.exito(
            PenduloSimple(periodo, t0, tEdo, tSerie, amps, coc, sol.t, DoubleArray(ys.size) { ys[it][0] }, DoubleArray(ys.size) { ys[it][1] }),
            CriterioParada.MetodoDirecto, MetodoId.FIS_PENDULO,
            errorEstimado = ErrorEstimado(4 * EPS * periodo, 4 * EPS, OrigenError.PASO_SUCESIVO),
            avisos = avisos,
            comprobacion = Comprobacion("el período de la EDO (RK45, rtol 1e-12, evento θ = 0) coincide con 4√(L/g)·K(m) a 1e-9", disc <= 1e-9, disc),
        )
    }

    /**
     * K(sin²(θ₀/2)) por la media aritmético-geométrica: K(m) = π/(2·agm(1, √(1 − m))) con √(1 − m) = cos(θ₀/2), que se calcula sin la
     * cancelación de 1 − sin²(θ₀/2) cerca de 180° (Abramowitz y Stegun 17.6). Se contrasta con la K de la 19D en las pruebas.
     */
    internal fun kAmplitud(theta0: Double): Double {
        var a = 1.0
        var b = cos(theta0 / 2)
        repeat(60) {
            if (abs(a - b) <= 2 * EPS * a) return PI / (a + b)
            val c = 0.5 * (a + b)
            b = sqrt(a * b)
            a = c
        }
        return PI / (a + b)
    }

    // ---------- doble péndulo ----------

    /** ω = M(θ)⁻¹·p con M = [[(m₁+m₂)l₁², m₂l₁l₂cos Δ], [m₂l₁l₂cos Δ, m₂l₂²]], Δ = θ₁ − θ₂. */
    private fun velocidades(p: ParametrosDoblePendulo, th1: Double, th2: Double, p1: Double, p2: Double, w: DoubleArray) {
        val c = p.m2 * p.l1 * p.l2 * cos(th1 - th2)
        val a = (p.m1 + p.m2) * p.l1 * p.l1
        val d = p.m2 * p.l2 * p.l2
        val det = a * d - c * c
        w[0] = (d * p1 - c * p2) / det
        w[1] = (a * p2 - c * p1) / det
    }

    /** El campo hamiltoniano: θ′ = ω, p₁′ = −m₂l₁l₂ω₁ω₂ sin Δ − (m₁+m₂)gl₁ sin θ₁, p₂′ = m₂l₁l₂ω₁ω₂ sin Δ − m₂gl₂ sin θ₂. */
    private fun campoHamilton(p: ParametrosDoblePendulo, y: DoubleArray, dy: DoubleArray, w: DoubleArray) {
        velocidades(p, y[0], y[1], y[2], y[3], w)
        val s = p.m2 * p.l1 * p.l2 * w[0] * w[1] * sin(y[0] - y[1])
        dy[0] = w[0]
        dy[1] = w[1]
        dy[2] = -s - (p.m1 + p.m2) * p.g * p.l1 * sin(y[0])
        dy[3] = s - p.m2 * p.g * p.l2 * sin(y[1])
    }

    /** E = ½ωᵀMω − (m₁+m₂)gl₁cos θ₁ − m₂gl₂cos θ₂. */
    fun energia(p: ParametrosDoblePendulo, th1: Double, th2: Double, w1: Double, w2: Double): Double {
        val c = p.m2 * p.l1 * p.l2 * cos(th1 - th2)
        val t = 0.5 * (p.m1 + p.m2) * p.l1 * p.l1 * w1 * w1 + 0.5 * p.m2 * p.l2 * p.l2 * w2 * w2 + c * w1 * w2
        return t - (p.m1 + p.m2) * p.g * p.l1 * cos(th1) - p.m2 * p.g * p.l2 * cos(th2)
    }

    /** p = M(θ)·ω. */
    private fun momentos(p: ParametrosDoblePendulo, th1: Double, th2: Double, w1: Double, w2: Double): DoubleArray {
        val c = p.m2 * p.l1 * p.l2 * cos(th1 - th2)
        return doubleArrayOf((p.m1 + p.m2) * p.l1 * p.l1 * w1 + c * w2, c * w1 + p.m2 * p.l2 * p.l2 * w2)
    }

    private class Etapas {
        val k1 = DoubleArray(4)
        val k2 = DoubleArray(4)
        val n1 = DoubleArray(4)
        val n2 = DoubleArray(4)
        val y1 = DoubleArray(4)
        val y2 = DoubleArray(4)
        val w = DoubleArray(2)
    }

    private val R3 = sqrt(3.0)
    private val A11 = 0.25
    private val A12 = 0.25 - R3 / 6
    private val A21 = 0.25 + R3 / 6
    private val A22 = 0.25

    /** Un paso de Gauss–Legendre de 2 etapas sobre [y] (en el sitio); false si el punto fijo de las etapas no converge. */
    private fun pasoGauss(p: ParametrosDoblePendulo, y: DoubleArray, h: Double, e: Etapas): Boolean {
        campoHamilton(p, y, e.k1, e.w)
        e.k1.copyInto(e.k2)
        val escala = max(1.0, y.maxOf { abs(it) })
        for (it in 0 until 60) {
            for (i in 0 until 4) {
                e.y1[i] = y[i] + h * (A11 * e.k1[i] + A12 * e.k2[i])
                e.y2[i] = y[i] + h * (A21 * e.k1[i] + A22 * e.k2[i])
            }
            campoHamilton(p, e.y1, e.n1, e.w)
            campoHamilton(p, e.y2, e.n2, e.w)
            var cambio = 0.0
            for (i in 0 until 4) cambio = max(cambio, max(abs(e.n1[i] - e.k1[i]), abs(e.n2[i] - e.k2[i])))
            e.n1.copyInto(e.k1)
            e.n2.copyInto(e.k2)
            if (h * cambio <= 2 * EPS * escala) {
                for (i in 0 until 4) y[i] += h * 0.5 * (e.k1[i] + e.k2[i])
                return true
            }
        }
        return false
    }

    /**
     * Integra el doble péndulo de [p] desde los ángulos y velocidades angulares iniciales con paso [h] hasta [tFinal]; a la vez, una trayectoria
     * vecina con θ₁ + [delta] para medir la separación (en el espacio (θ₁, θ₂, ω₁, ω₂)).
     */
    fun doblePendulo(
        p: ParametrosDoblePendulo, th1: Double, th2: Double, w1: Double, w2: Double, tFinal: Double, h: Double, delta: Double = 1e-9,
        ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados),
    ): Resultado<DoblePendulo> {
        for ((n, v) in listOf("m₁" to p.m1, "m₂" to p.m2, "l₁" to p.l1, "l₂" to p.l2, "g" to p.g)) {
            if (!(v > 0) || !v.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido(n, "debe ser positivo"))
        }
        if (listOf(th1, th2, w1, w2).any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ParametroInvalido("condiciones iniciales", "deben ser números finitos"))
        if (!(tFinal > 0) || !tFinal.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("tiempo final", "debe ser positivo"))
        if (!(h > 0) || h > tFinal) return Resultado.fallo(ErrorNumerico.ParametroInvalido("h", "el paso debe ser positivo y menor que el tiempo final"))
        if (!(delta > 0) || delta > 0.1) return Resultado.fallo(ErrorNumerico.ParametroInvalido("δ", "la perturbación debe estar entre 0 y 0,1"))
        val n = Math.ceil(tFinal / h - 1e-9).toLong()
        if (n > MAX_PASOS) return Resultado.fallo(ErrorNumerico.ParametroInvalido("h", "hacen falta $n pasos (más de $MAX_PASOS): aumente h o reduzca el tiempo"))
        val paso = tFinal / n
        val y = DoubleArray(4).also { momentos(p, th1, th2, w1, w2).copyInto(it, 2); it[0] = th1; it[1] = th2 }
        val z = DoubleArray(4).also { momentos(p, th1 + delta, th2, w1, w2).copyInto(it, 2); it[0] = th1 + delta; it[1] = th2 }
        val e0 = energia(p, th1, th2, w1, w2)
        val escalaE = max(abs(e0), (p.m1 + p.m2) * p.g * p.l1 + p.m2 * p.g * p.l2)
        val cada = max(1L, n / MAX_MUESTRAS)
        val muestras = (n / cada + 2).toInt()
        val ts = ArrayList<Double>(muestras)
        val a1 = ArrayList<Double>(muestras)
        val a2 = ArrayList<Double>(muestras)
        val v1 = ArrayList<Double>(muestras)
        val v2 = ArrayList<Double>(muestras)
        val de = ArrayList<Double>(muestras)
        val sep = ArrayList<Double>(muestras)
        val e = Etapas()
        val wz = DoubleArray(2)
        fun guardar(k: Long) {
            velocidades(p, y[0], y[1], y[2], y[3], e.w)
            velocidades(p, z[0], z[1], z[2], z[3], wz)
            ts.add(k * paso)
            a1.add(y[0]); a2.add(y[1]); v1.add(e.w[0]); v2.add(e.w[1])
            de.add((energia(p, y[0], y[1], e.w[0], e.w[1]) - e0) / escalaE)
            sep.add(sqrt((z[0] - y[0]).let { it * it } + (z[1] - y[1]).let { it * it } + (wz[0] - e.w[0]).let { it * it } + (wz[1] - e.w[1]).let { it * it }))
        }
        guardar(0)
        for (k in 1..n) {
            if (k % 256 == 0L) {
                ctx.punto()
                ctx.progreso(k.toDouble() / n, null)
            }
            ctx.contarEvaluaciones(8)
            if (!pasoGauss(p, y, paso, e) || !pasoGauss(p, z, paso, e)) {
                return Resultado.fallo(ErrorNumerico.NoConverge(0, 60, "las etapas de Gauss–Legendre no convergen en t = ${"%.4g".formatearRaiz(k * paso)}: reduzca el paso h"))
            }
            if (y.any { !it.isFinite() }) return Resultado.fallo(ErrorNumerico.ResultadoNoFinito("la integración se desbordó: reduzca el paso h"))
            if (k % cada == 0L || k == n) guardar(k)
        }
        val sepA = sep.toDoubleArray()
        val tA = ts.toDoubleArray()
        val lyap = pendiente(tA, sepA, delta)
        val deriva = de.toDoubleArray()
        val maxDeriva = deriva.maxOf { abs(it) }
        val avisos = ArrayList<Aviso>()
        if (lyap != null && lyap > 0.05) avisos.add(Aviso(CodigoAviso.GENERAL, "Movimiento caótico: dos trayectorias que empiezan a ${"%.1e".formatearRaiz(delta)} se separan como e^(λt) con λ ≈ ${"%.3g".formatearRaiz(lyap)}; los detalles de la trayectoria a largo plazo no son predecibles, aunque la energía se conserve."))
        if (maxDeriva > 1e-6) avisos.add(Aviso(CodigoAviso.PRECISION_LIMITADA, "La energía varía hasta un ${"%.2e".formatearRaiz(maxDeriva)} relativo: reduzca el paso h."))
        return Resultado.exito(
            DoblePendulo(p, tA, a1.toDoubleArray(), a2.toDoubleArray(), v1.toDoubleArray(), v2.toDoubleArray(), deriva, e0, sepA, delta, lyap, n.toInt()),
            CriterioParada.MetodoDirecto, MetodoId.FIS_DOBLE_PENDULO,
            iteraciones = n.toInt(),
            errorEstimado = ErrorEstimado(maxDeriva * escalaE, maxDeriva, OrigenError.PASO_SUCESIVO),
            avisos = avisos,
            comprobacion = Comprobacion("conservación de la energía: máx |E(t) − E₀|/escala ≤ 1e-6 (Gauss–Legendre simpléctico)", maxDeriva <= 1e-6, maxDeriva),
        )
    }

    /**
     * La pendiente de ln(sep) frente a t (mínimos cuadrados) desde que sep pasa de 10·δ hasta que llega a 1e-2 (antes de saturar); la separación
     * oscila, así que se toma todo ese tramo de tiempo. null si es demasiado corto.
     */
    private fun pendiente(t: DoubleArray, sep: DoubleArray, delta: Double): Double? {
        val i0 = sep.indexOfFirst { it > 10 * delta }
        if (i0 < 0) return null
        val i1 = (i0 until sep.size).firstOrNull { sep[it] >= 1e-2 } ?: return null
        if (i1 - i0 < 8) return null
        val xs = (i0 until i1).map { t[it] }
        val ys = (i0 until i1).map { ln(sep[it]) }
        val mx = xs.average()
        val my = ys.average()
        val sxx = xs.sumOf { (it - mx) * (it - mx) }
        if (sxx == 0.0) return null
        return xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / sxx
    }

    // ---------- proyectil ----------

    /** Tiempo de vuelo y alcance sin rozamiento o con rozamiento lineal (coeficiente [k] por unidad de masa), cerrados. */
    internal fun vueloCerrado(v0: Double, alfa: Double, g: Double, k: Double, lineal: Boolean): Pair<Double, Double> {
        val vx = v0 * cos(alfa)
        val vy = v0 * sin(alfa)
        if (!lineal || k == 0.0) {
            val tv = 2 * vy / g
            return tv to vx * tv
        }
        val a = 1 + k * vy / g
        val u = a + LambertW.w(-a * exp(-a), 0)
        val tv = u / k
        return tv to vx / k * -Math.expm1(-u)
    }

    private fun posicionLineal(v0: Double, alfa: Double, g: Double, k: Double, t: Double): Pair<Double, Double> {
        val vx = v0 * cos(alfa)
        val vy = v0 * sin(alfa)
        if (k == 0.0) return vx * t to vy * t - 0.5 * g * t * t
        val f = -Math.expm1(-k * t) / k
        return vx * f to (vy + g / k) * f - g * t / k
    }

    private class Trayectoria(val x: DoubleArray, val y: DoubleArray, val alcance: Double, val tiempo: Double, val altura: Double)

    private fun trayectoria(v0: Double, alfa: Double, g: Double, k: Double, r: Rozamiento, puntos: Int, ctx: ContextoCalculo): Trayectoria? {
        if (r != Rozamiento.CUADRATICO) {
            val (tv, alc) = vueloCerrado(v0, alfa, g, k, r == Rozamiento.LINEAL)
            val kk = if (r == Rozamiento.LINEAL) k else 0.0
            val xs = DoubleArray(puntos)
            val ys = DoubleArray(puntos)
            for (i in 0 until puntos) {
                val (x, y) = posicionLineal(v0, alfa, g, kk, tv * i / (puntos - 1))
                xs[i] = x
                ys[i] = max(y, 0.0)
            }
            ys[puntos - 1] = 0.0
            // altura máxima: en vy = 0 (t* = ln(1 + k·vy/g)/k, o vy/g)
            val vy = v0 * sin(alfa)
            val tm = if (kk == 0.0) vy / g else Math.log1p(kk * vy / g) / kk
            return Trayectoria(xs, ys, alc, tv, posicionLineal(v0, alfa, g, kk, tm).second)
        }
        // cuadrático: x″ = −k|v|vx, y″ = −g − k|v|vy, hasta y = 0 bajando
        val sistema = SistemaEdo(listOf("x", "y", "vx", "vy"), autonomo = true, campo = CampoEdo { _, s, d ->
            val v = hypot(s[2], s[3])
            d[0] = s[2]; d[1] = s[3]; d[2] = -k * v * s[2]; d[3] = -g - k * v * s[3]
        })
        val tCota = 2 * v0 * sin(alfa) / g + 1e-9
        val r1 = Integrador.resolver(
            MetodoId.EDO_RK45, sistema, 0.0, tCota * 1.01, doubleArrayOf(0.0, 0.0, v0 * cos(alfa), v0 * sin(alfa)),
            OpcionesEdo(rtol = 1e-11, comprobar = false, puntosSalida = puntos, evento = FuncionEvento { t, s -> if (t <= 0.0) 1.0 else s[1] }, eventoTerminal = true), ctx,
        ) as? Resultado.Exito ?: return null
        val ev = r1.valor.eventos.firstOrNull() ?: return null
        val sol = r1.valor
        val ys = sol.y
        val keep = sol.t.indices.filter { sol.t[it] <= ev.t }
        val xs = (keep.map { ys[it][0] } + ev.y[0]).toDoubleArray()
        val yv = (keep.map { max(ys[it][1], 0.0) } + 0.0).toDoubleArray()
        return Trayectoria(xs, yv, ev.y[0], ev.t, yv.max())
    }

    /**
     * El proyectil con rapidez [v0], ángulo [alfa] (radianes, en (0, π/2)), gravedad [g] y rozamiento [r] de coeficiente [k] (por unidad de masa:
     * a = −k·v en el lineal, a = −k|v|·v en el cuadrático).
     */
    fun proyectil(v0: Double, alfa: Double, g: Double, r: Rozamiento, k: Double, ctx: ContextoCalculo = ContextoLimitado(Limites.Predeterminados)): Resultado<Proyectil> {
        if (!(v0 > 0) || !v0.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("v₀", "la rapidez debe ser positiva"))
        if (!(alfa > 0 && alfa < PI / 2)) return Resultado.fallo(ErrorNumerico.ParametroInvalido("ángulo", "entre 0 y 90°"))
        if (!(g > 0) || !g.isFinite()) return Resultado.fallo(ErrorNumerico.ParametroInvalido("g", "la gravedad debe ser positiva"))
        if (r != Rozamiento.NINGUNO && (!(k >= 0) || !k.isFinite())) return Resultado.fallo(ErrorNumerico.ParametroInvalido("k", "el coeficiente de rozamiento debe ser ≥ 0"))
        val kk = if (r == Rozamiento.NINGUNO) 0.0 else k
        val tr = trayectoria(v0, alfa, g, kk, r, 201, ctx) ?: return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "no se pudo integrar la trayectoria"))
        // alcance frente al ángulo y el máximo por Brent
        fun alcance(a: Double): Double = if (r == Rozamiento.CUADRATICO) trayectoria(v0, a, g, kk, r, 3, ctx)?.alcance ?: Double.NaN else vueloCerrado(v0, a, g, kk, r == Rozamiento.LINEAL).second
        val grados = DoubleArray(89) { (it + 1).toDouble() }
        val alcances = DoubleArray(grados.size) { ctx.punto(); alcance(grados[it] * PI / 180) }
        val mejor = alcances.indices.maxByOrNull { alcances[it] }!!
        val a0 = (grados[mejor] - 1).coerceAtLeast(0.5) * PI / 180
        val b0 = (grados[mejor] + 1).coerceAtMost(89.5) * PI / 180
        val opt = BrentMin.minimizar(FuncionEscalar { -alcance(it) }, a0, b0, ParametrosMinimo(tolAbs = 1e-10, tolRel = 1e-10), ctx)
        val alfaOpt = (opt as? Resultado.Exito)?.valor?.x ?: return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "no se encontró el ángulo de alcance máximo"))
        val trOpt = trayectoria(v0, alfaOpt, g, kk, r, 201, ctx) ?: return Resultado.fallo(ErrorNumerico.NoConverge(0, 0, "no se pudo integrar la trayectoria óptima"))
        val avisos = ArrayList<Aviso>()
        // comprobación: el cerrado contra la EDO (lineal y sin rozamiento) o la EDO con rtol 10 veces menor (cuadrático)
        val comp = comprobarProyectil(v0, alfa, g, kk, r, tr.alcance, ctx)
        if (r == Rozamiento.NINGUNO) avisos.add(Aviso(CodigoAviso.GENERAL, "Sin rozamiento el alcance es v₀²·sin(2α)/g y es máximo a 45°."))
        return Resultado.exito(
            Proyectil(r, alfa, tr.x, tr.y, tr.alcance, tr.tiempo, tr.altura, alfaOpt, trOpt.alcance, trOpt.x, trOpt.y, grados, alcances),
            CriterioParada.MetodoDirecto, MetodoId.FIS_PROYECTIL,
            avisos = avisos,
            comprobacion = comp,
        )
    }

    private fun comprobarProyectil(v0: Double, alfa: Double, g: Double, k: Double, r: Rozamiento, alcance: Double, ctx: ContextoCalculo): Comprobacion {
        // la EDO del modelo (lineal o cuadrático) con RK45 y rtol 1e-12
        val sistema = SistemaEdo(listOf("x", "y", "vx", "vy"), autonomo = true, campo = CampoEdo { _, s, d ->
            val f = if (r == Rozamiento.CUADRATICO) k * hypot(s[2], s[3]) else k
            d[0] = s[2]; d[1] = s[3]; d[2] = -f * s[2]; d[3] = -g - f * s[3]
        })
        val res = Integrador.resolver(
            MetodoId.EDO_RK45, sistema, 0.0, 2 * v0 * sin(alfa) / g * 1.02 + 1e-9, doubleArrayOf(0.0, 0.0, v0 * cos(alfa), v0 * sin(alfa)),
            OpcionesEdo(rtol = 1e-12, comprobar = false, evento = FuncionEvento { t, s -> if (t <= 0.0) 1.0 else s[1] }, eventoTerminal = true), ctx,
        )
        val x = (res as? Resultado.Exito)?.valor?.eventos?.firstOrNull()?.y?.get(0) ?: return Comprobacion("el alcance con la EDO (RK45, rtol 1e-12)", false, Double.POSITIVE_INFINITY)
        val d = abs(x - alcance) / max(alcance, Double.MIN_VALUE)
        return Comprobacion("el alcance coincide con el de la EDO integrada con RK45 (rtol 1e-12) a 1e-8", d <= 1e-8, d)
    }
}
